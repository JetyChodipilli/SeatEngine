package com.seatsure.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CatalogControllerTest {
    @Test
    void returnsSeatsForShowsScreen() {
        MovieRepo movies = mock(MovieRepo.class);
        ShowRepo shows = mock(ShowRepo.class);
        SeatRepo seats = mock(SeatRepo.class);
        Show show = new Show();
        show.id = 3L;
        show.screenId = 9L;
        Seat seat = new Seat();
        seat.id = 11L;
        seat.screenId = 9L;
        seat.rowLabel = "A";
        seat.number = 1;
        seat.tier = Seat.Tier.REGULAR;
        when(shows.findById(3L)).thenReturn(Optional.of(show));
        when(seats.findByScreenIdOrderByRowLabelAscNumberAsc(9L)).thenReturn(List.of(seat));

        var result = new CatalogController(movies, shows, seats).seatMap(3L);

        assertEquals(1, result.size());
        assertEquals("A", result.getFirst().rowLabel());
        verify(seats).findByScreenIdOrderByRowLabelAscNumberAsc(9L);
    }
}
