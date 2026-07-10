package com.seatsure.booking;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class BookingFinalizer {
    private final HoldRepo holds;
    private final BookingRepo bookings;
    private final OutboxRepo outbox;

    BookingFinalizer(HoldRepo holds, BookingRepo bookings, OutboxRepo outbox) {
        this.holds = holds;
        this.bookings = bookings;
        this.outbox = outbox;
    }

    @Transactional
    Booking complete(Long bookingId, Long userId, Long showId, List<Long> holdIds,
                     Booking.Status result) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        List<SeatHold> selectedHolds = holds.findAllById(holdIds);
        if (selectedHolds.size() != holdIds.size()
                || selectedHolds.stream().anyMatch(h -> !h.userId.equals(userId)
                || !h.showId.equals(showId) || h.status != SeatHold.HoldStatus.HELD)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "One or more holds are invalid");
        }

        selectedHolds.forEach(hold -> {
            hold.active = null;
            hold.status = result == Booking.Status.CONFIRMED
                    ? SeatHold.HoldStatus.CONFIRMED : SeatHold.HoldStatus.EXPIRED;
        });
        holds.saveAll(selectedHolds);
        booking.status = result;
        Booking saved = bookings.save(booking);

        OutboxEvent event = new OutboxEvent();
        event.aggregateType = "Booking";
        event.aggregateId = saved.id.toString();
        event.eventType = result == Booking.Status.CONFIRMED
                ? "BOOKING_CONFIRMED" : "BOOKING_FAILED";
        event.payload = "{\"eventId\":\"" + event.id + "\",\"bookingId\":" + saved.id
                + ",\"type\":\"" + event.eventType + "\"}";
        outbox.save(event);
        return saved;
    }
}
