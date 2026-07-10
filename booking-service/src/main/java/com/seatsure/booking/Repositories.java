package com.seatsure.booking;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

interface HoldRepo extends JpaRepository<SeatHold, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select h from SeatHold h where h.showId=:show and h.seatId=:seat and h.active=true")
    Optional<SeatHold> locked(@Param("show") Long show, @Param("seat") Long seat);

    Optional<SeatHold> findByShowIdAndSeatIdAndActiveTrue(Long show, Long seat);

    List<SeatHold> findByStatusAndExpiresAtBefore(SeatHold.HoldStatus status, Instant time);
}

interface BookingRepo extends JpaRepository<Booking, Long> {
    Optional<Booking> findByIdempotencyKey(String key);

    @Modifying
    @Transactional
    @Query(value = """
            INSERT IGNORE INTO booking
              (user_id, show_id, status, total_amount, idempotency_key, created_at)
            VALUES (:userId, :showId, 'PENDING', :amount, :idempotencyKey, :createdAt)
            """, nativeQuery = true)
    int claim(@Param("userId") Long userId,
              @Param("showId") Long showId,
              @Param("amount") BigDecimal amount,
              @Param("idempotencyKey") String idempotencyKey,
              @Param("createdAt") Instant createdAt);
}

interface OutboxRepo extends JpaRepository<OutboxEvent, String> {
    List<OutboxEvent> findTop100ByPublishedFalseOrderByCreatedAt();
}
