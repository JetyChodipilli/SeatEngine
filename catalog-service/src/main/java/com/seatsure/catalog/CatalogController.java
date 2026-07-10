package com.seatsure.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

interface MovieRepo extends JpaRepository<Movie, Long> {}

interface ShowRepo extends JpaRepository<Show, Long> {}

interface SeatRepo extends JpaRepository<Seat, Long> {
    List<Seat> findByScreenIdOrderByRowLabelAscNumberAsc(Long screenId);
}

@RestController
class CatalogController {
    private final MovieRepo movies;
    private final ShowRepo shows;
    private final SeatRepo seats;

    CatalogController(MovieRepo movies, ShowRepo shows, SeatRepo seats) {
        this.movies = movies;
        this.shows = shows;
        this.seats = seats;
    }

    record MovieResponse(Long id, String title, Integer durationMins, String genre) {
        static MovieResponse from(Movie movie) {
            return new MovieResponse(movie.id, movie.title, movie.durationMins, movie.genre);
        }
    }

    record ShowResponse(Long id, Long movieId, Long screenId, Instant startTime,
                        Instant endTime, BigDecimal basePrice) {
        static ShowResponse from(Show show) {
            return new ShowResponse(show.id, show.movieId, show.screenId, show.startTime,
                    show.endTime, show.basePrice);
        }
    }

    record SeatResponse(Long id, Long screenId, String rowLabel, Integer number, Seat.Tier tier) {
        static SeatResponse from(Seat seat) {
            return new SeatResponse(seat.id, seat.screenId, seat.rowLabel, seat.number, seat.tier);
        }
    }

    record ShowWriteRequest(Long movieId, Long screenId, Instant startTime,
                            Instant endTime, BigDecimal basePrice) {
        Show toEntity(Long id) {
            Show show = new Show();
            show.id = id;
            show.movieId = movieId;
            show.screenId = screenId;
            show.startTime = startTime;
            show.endTime = endTime;
            show.basePrice = basePrice;
            return show;
        }
    }

    @GetMapping("/movies")
    List<MovieResponse> movies() {
        return movies.findAll().stream().map(MovieResponse::from).toList();
    }

    @GetMapping("/shows/{id}")
    ShowResponse show(@PathVariable Long id) {
        return ShowResponse.from(findShow(id));
    }

    @GetMapping("/shows/{id}/seats")
    @Cacheable(value = "seatMap", key = "#id")
    List<SeatResponse> seatMap(@PathVariable Long id) {
        return seats.findByScreenIdOrderByRowLabelAscNumberAsc(findShow(id).screenId)
                .stream().map(SeatResponse::from).toList();
    }

    @PostMapping("/admin/shows")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    ShowResponse create(@RequestBody ShowWriteRequest request) {
        return ShowResponse.from(shows.save(request.toEntity(null)));
    }

    @PutMapping("/admin/shows/{showId}")
    @PreAuthorize("hasRole('ADMIN')")
    @CacheEvict(value = "seatMap", key = "#showId")
    ShowResponse update(@PathVariable Long showId, @RequestBody ShowWriteRequest request) {
        if (!shows.existsById(showId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Show not found");
        }
        return ShowResponse.from(shows.save(request.toEntity(showId)));
    }

    private Show findShow(Long id) {
        return shows.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Show not found"));
    }
}
