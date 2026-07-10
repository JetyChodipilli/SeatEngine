package com.seatsure.booking;

import feign.RequestInterceptor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "payment", url = "${services.payment-url:http://localhost:8084}",
        configuration = FeignCorrelationConfig.class)
interface PaymentClient {
    @PostMapping("/payments/charge")
    ResponseEntity<Object> charge(@RequestHeader("Idempotency-Key") String key,
                                  @RequestBody Map<String, Object> body);
}

class FeignCorrelationConfig {
    @Bean
    RequestInterceptor correlation() {
        return template -> {
            String id = MDC.get("traceId");
            if (id != null) template.header("X-Correlation-Id", id);
        };
    }
}

@Service
class BookingService {
    private final HoldRepo holds;
    private final BookingRepo bookings;
    private final OutboxRepo outbox;
    private final SeatLockStrategy locks;
    private final PaymentClient payments;
    private final KafkaTemplate<String, String> kafka;
    private final BookingFinalizer finalizer;

    BookingService(HoldRepo holds, BookingRepo bookings, OutboxRepo outbox,
                   SeatLockStrategy locks, PaymentClient payments,
                   KafkaTemplate<String, String> kafka, BookingFinalizer finalizer) {
        this.holds = holds;
        this.bookings = bookings;
        this.outbox = outbox;
        this.locks = locks;
        this.payments = payments;
        this.kafka = kafka;
        this.finalizer = finalizer;
    }

    List<SeatHold> hold(Long show, Long user, List<Long> seats) {
        if (seats == null || seats.isEmpty()) throw new IllegalArgumentException("seatIds required");
        if (seats.stream().distinct().count() != seats.size()) {
            throw new IllegalArgumentException("seatIds must be unique");
        }
        return locks.hold(show, user, seats);
    }

    Booking confirm(String key, Long user, Long show, List<Long> holdIds, BigDecimal amount) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("Idempotency-Key required");
        if (holdIds == null || holdIds.isEmpty()) throw new IllegalArgumentException("holdIds required");
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("positive amount required");

        Booking cached = bookings.findByIdempotencyKey(key).orElse(null);
        if (cached != null) return cached;

        int inserted = bookings.claim(user, show, amount, key, Instant.now());
        Booking booking = bookings.findByIdempotencyKey(key).orElseThrow();
        if (inserted == 0) return booking;

        Booking.Status result;
        try {
            ResponseEntity<Object> response = payments.charge(key,
                    Map.of("bookingId", booking.id, "amount", amount));
            result = response.getStatusCode().is2xxSuccessful()
                    ? Booking.Status.CONFIRMED : Booking.Status.FAILED;
        } catch (Exception ignored) {
            result = Booking.Status.FAILED;
        }
        return finalizer.complete(booking.id, user, show, holdIds, result);
    }

    void release(SeatHold hold) {
        hold.active = null;
        hold.status = SeatHold.HoldStatus.EXPIRED;
        holds.save(hold);
    }

    @Scheduled(fixedDelay = 500)
    void poll() {
        outbox.findTop100ByPublishedFalseOrderByCreatedAt().forEach(event ->
                kafka.send("booking-events", event.aggregateId, event.payload)
                        .whenComplete((result, failure) -> {
                            if (failure == null) {
                                event.published = true;
                                outbox.save(event);
                            }
                        }));
    }

    @Scheduled(fixedDelay = 30000)
    void expire() {
        holds.findByStatusAndExpiresAtBefore(SeatHold.HoldStatus.HELD, Instant.now())
                .forEach(this::release);
    }
}
