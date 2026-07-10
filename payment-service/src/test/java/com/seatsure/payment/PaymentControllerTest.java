package com.seatsure.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class PaymentControllerTest {
    @Test
    void duplicateChargeReturnsStoredPayment() {
        PaymentRepo repo = mock(PaymentRepo.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        Payment stored = new Payment();
        stored.id = 4L;
        stored.bookingId = 8L;
        stored.amount = new BigDecimal("500");
        stored.status = Payment.Status.SUCCESS;
        stored.provider = "mock";
        when(repo.findByIdempotencyKey("pay-once")).thenReturn(Optional.of(stored));

        var result = new PaymentController(repo, kafka, 0, 0)
                .charge("pay-once", new PaymentController.Charge(8L, new BigDecimal("500")));

        assertEquals(4L, result.id());
        assertEquals("SUCCESS", result.status());
        verify(repo, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
        verifyNoInteractions(kafka);
    }
}
