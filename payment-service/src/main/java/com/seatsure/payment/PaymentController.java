package com.seatsure.payment;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Entity
class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    Long bookingId;
    @Column(precision = 10, scale = 2) BigDecimal amount;
    @Enumerated(EnumType.STRING) Status status;
    @Column(unique = true, nullable = false) String idempotencyKey;
    String provider;
    String transactionRef;
    Instant createdAt = Instant.now();
    enum Status { PENDING, SUCCESS, FAILED }
}

interface PaymentRepo extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String key);
}

@RestController
@RequestMapping("/payments")
class PaymentController {
    private final PaymentRepo repo;
    private final KafkaTemplate<String, String> kafka;
    private final double failureRate;
    private final long latencyMs;

    PaymentController(PaymentRepo repo, KafkaTemplate<String, String> kafka,
                      @Value("${payment.mock.failure-rate:0}") double failureRate,
                      @Value("${payment.mock.latency-ms:100}") long latencyMs) {
        if (failureRate < 0 || failureRate > 1) throw new IllegalArgumentException("failure-rate must be 0..1");
        this.repo = repo;
        this.kafka = kafka;
        this.failureRate = failureRate;
        this.latencyMs = Math.max(0, latencyMs);
    }

    record Charge(Long bookingId, BigDecimal amount) {}
    record PaymentResponse(Long id, Long bookingId, BigDecimal amount, String status,
                           String provider, String transactionRef, Instant createdAt) {
        static PaymentResponse from(Payment payment) {
            return new PaymentResponse(payment.id, payment.bookingId, payment.amount,
                    payment.status.name(), payment.provider, payment.transactionRef, payment.createdAt);
        }
    }

    @PostMapping("/charge")
    @CircuitBreaker(name = "paymentGateway", fallbackMethod = "fallback")
    @Retry(name = "paymentGateway")
    @RateLimiter(name = "paymentGateway")
    @Bulkhead(name = "paymentGateway")
    PaymentResponse charge(@RequestHeader("Idempotency-Key") String key, @RequestBody Charge charge) {
        validate(key, charge);
        Payment existing = repo.findByIdempotencyKey(key).orElse(null);
        if (existing != null) return PaymentResponse.from(existing);
        simulateGateway();

        Payment payment = new Payment();
        payment.bookingId = charge.bookingId();
        payment.amount = charge.amount();
        payment.idempotencyKey = key;
        payment.status = Payment.Status.SUCCESS;
        payment.provider = "mock";
        payment.transactionRef = UUID.randomUUID().toString();
        try {
            payment = repo.saveAndFlush(payment);
        } catch (DataIntegrityViolationException race) {
            return PaymentResponse.from(repo.findByIdempotencyKey(key).orElseThrow());
        }
        kafka.send("payment-events", payment.bookingId.toString(), event(payment, "PaymentSucceeded"));
        return PaymentResponse.from(payment);
    }

    PaymentResponse fallback(String key, Charge charge, Throwable failure) {
        validate(key, charge);
        Payment existing = repo.findByIdempotencyKey(key).orElse(null);
        if (existing != null) return PaymentResponse.from(existing);
        Payment payment = new Payment();
        payment.bookingId = charge.bookingId();
        payment.amount = charge.amount();
        payment.idempotencyKey = key;
        payment.status = Payment.Status.FAILED;
        payment.provider = "mock";
        try {
            payment = repo.saveAndFlush(payment);
        } catch (DataIntegrityViolationException race) {
            return PaymentResponse.from(repo.findByIdempotencyKey(key).orElseThrow());
        }
        kafka.send("payment-events", payment.bookingId.toString(), event(payment, "PaymentFailed"));
        return PaymentResponse.from(payment);
    }

    @GetMapping("/{id}")
    PaymentResponse get(@PathVariable Long id) {
        return repo.findById(id).map(PaymentResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
    }

    private void validate(String key, Charge charge) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("Idempotency-Key required");
        if (charge.bookingId() == null || charge.amount() == null || charge.amount().signum() <= 0) {
            throw new IllegalArgumentException("bookingId and positive amount are required");
        }
    }

    private void simulateGateway() {
        try {
            Thread.sleep(latencyMs);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Payment interrupted", interrupted);
        }
        if (ThreadLocalRandom.current().nextDouble() < failureRate) {
            throw new IllegalStateException("Mock provider failure");
        }
    }

    private String event(Payment payment, String type) {
        return "{\"eventId\":\"" + UUID.randomUUID() + "\",\"paymentId\":" + payment.id
                + ",\"bookingId\":" + payment.bookingId + ",\"type\":\"" + type + "\"}";
    }
}
