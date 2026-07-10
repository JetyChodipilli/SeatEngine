package com.seatsure.booking;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/bookings")
class BookingController {
    private final BookingService service;
    private final BookingRepo bookings;
    private final HoldRepo holds;

    BookingController(BookingService service, BookingRepo bookings, HoldRepo holds) {
        this.service = service;
        this.bookings = bookings;
        this.holds = holds;
    }

    record HoldRequest(Long showId, List<Long> seatIds) {}
    record ConfirmRequest(Long showId, List<Long> holdIds, BigDecimal totalAmount) {}
    record HoldResponse(Long id, Long showId, Long seatId, Instant expiresAt, String status) {
        static HoldResponse from(SeatHold hold) {
            return new HoldResponse(hold.id, hold.showId, hold.seatId, hold.expiresAt,
                    hold.status.name());
        }
    }
    record BookingResponse(Long id, Long showId, String status, BigDecimal totalAmount,
                           Instant createdAt) {
        static BookingResponse from(Booking booking) {
            return new BookingResponse(booking.id, booking.showId, booking.status.name(),
                    booking.totalAmount, booking.createdAt);
        }
    }

    @PostMapping("/hold")
    ResponseEntity<List<HoldResponse>> hold(@RequestBody HoldRequest request, Principal principal) {
        List<HoldResponse> response = service.hold(request.showId(), userId(principal), request.seatIds())
                .stream().map(HoldResponse::from).toList();
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/confirm")
    BookingResponse confirm(@RequestHeader("Idempotency-Key") String key,
                            @RequestBody ConfirmRequest request, Principal principal) {
        return BookingResponse.from(service.confirm(key, userId(principal), request.showId(),
                request.holdIds(), request.totalAmount()));
    }

    @GetMapping("/{id}")
    BookingResponse get(@PathVariable Long id, Principal principal) {
        Booking booking = bookings.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        if (!booking.userId.equals(userId(principal))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Booking belongs to another user");
        }
        return BookingResponse.from(booking);
    }

    @DeleteMapping("/hold/{id}")
    ResponseEntity<Void> release(@PathVariable Long id, Principal principal) {
        SeatHold hold = holds.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hold not found"));
        if (!hold.userId.equals(userId(principal))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Hold belongs to another user");
        }
        service.release(hold);
        return ResponseEntity.noContent().build();
    }

    private Long userId(Principal principal) {
        return Long.valueOf(principal.getName());
    }
}
