package com.seatsure.booking;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class BookingServiceTest {
    @Test
    void duplicateConfirmationReturnsOriginalWithoutChargingAgain() {
        HoldRepo holds = mock(HoldRepo.class);
        BookingRepo bookings = mock(BookingRepo.class);
        OutboxRepo outbox = mock(OutboxRepo.class);
        SeatLockStrategy locks = mock(SeatLockStrategy.class);
        PaymentClient payments = mock(PaymentClient.class);
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        BookingFinalizer finalizer = mock(BookingFinalizer.class);
        Booking existing = new Booking();
        existing.id = 10L;
        existing.idempotencyKey = "same-key";
        existing.status = Booking.Status.CONFIRMED;
        when(bookings.findByIdempotencyKey("same-key")).thenReturn(Optional.of(existing));

        Booking result = new BookingService(holds, bookings, outbox, locks, payments, kafka, finalizer)
                .confirm("same-key", 1L, 1L, List.of(1L), new BigDecimal("250"));

        assertSame(existing, result);
        verifyNoInteractions(payments, outbox, finalizer);
    }

    @Test
    void holdRejectsEmptySeatList() {
        BookingService service = new BookingService(mock(HoldRepo.class), mock(BookingRepo.class),
                mock(OutboxRepo.class), mock(SeatLockStrategy.class), mock(PaymentClient.class),
                mock(KafkaTemplate.class), mock(BookingFinalizer.class));
        assertThrows(IllegalArgumentException.class, () -> service.hold(1L, 1L, List.of()));
    }
}
