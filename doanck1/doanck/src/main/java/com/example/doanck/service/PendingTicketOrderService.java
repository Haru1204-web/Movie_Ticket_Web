package com.example.doanck.service;

import com.example.doanck.model.Booking;
import com.example.doanck.model.Movie;
import com.example.doanck.model.PendingTicketOrder;
import com.example.doanck.model.Showtime;
import com.example.doanck.model.Ticket;
import com.example.doanck.model.User;
import com.example.doanck.repository.PendingTicketOrderRepository;
import com.example.doanck.repository.ShowtimeRepository;
import com.example.doanck.repository.TicketRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PendingTicketOrderService {

    private final PendingTicketOrderRepository pendingTicketOrderRepository;
    private final TicketRepository ticketRepository;
    private final ShowtimeRepository showtimeRepository;
    private final MovieService movieService;
    private final UserService userService;
    private final BookingService bookingService;

    public PendingTicketOrderService(
            PendingTicketOrderRepository pendingTicketOrderRepository,
            TicketRepository ticketRepository,
            ShowtimeRepository showtimeRepository,
            MovieService movieService,
            UserService userService,
            BookingService bookingService) {
        this.pendingTicketOrderRepository = pendingTicketOrderRepository;
        this.ticketRepository = ticketRepository;
        this.showtimeRepository = showtimeRepository;
        this.movieService = movieService;
        this.userService = userService;
        this.bookingService = bookingService;
    }

    public void fulfillPendingOrdersForUser(String username) {
        List<PendingTicketOrder> pendingOrders =
                pendingTicketOrderRepository.findByUsernameAndProcessedTrueAndFulfilledFalse(username);

        for (PendingTicketOrder pendingOrder : pendingOrders) {
            fulfillPendingOrder(pendingOrder);
        }
    }

    public boolean fulfillPendingOrder(PendingTicketOrder pendingOrder) {
        if (pendingOrder == null || pendingOrder.isFulfilled()) {
            return true;
        }

        User user = userService.findByUsername(pendingOrder.getUsername());
        if (user == null || pendingOrder.getSeats() == null || pendingOrder.getSeats().isBlank()) {
            return false;
        }

        Showtime showtime = resolveShowtime(pendingOrder.getShowtimeId(), pendingOrder.getMovieId());
        String[] seatList = pendingOrder.getSeats().split(",");
        int resolvedSeats = 0;
        Booking booking = null;

        for (String seatValue : seatList) {
            String seatNumber = seatValue.trim();
            if (seatNumber.isEmpty()) {
                continue;
            }

            boolean exists = showtime != null
                    ? ticketRepository.existsByUserUsernameAndSeatNumberAndShowtimeId(
                            user.getUsername(), seatNumber, showtime.getId())
                    : ticketRepository.existsByUserUsernameAndSeatNumberAndShowtimeIsNull(
                            user.getUsername(), seatNumber);

            if (exists) {
                resolvedSeats++;
                continue;
            }

            if (bookingService.isSeatBooked(seatNumber, showtime)) {
                continue;
            }

            if (booking == null) {
                booking = bookingService.createBooking(user, showtime);
            }

            Ticket ticket = new Ticket();
            ticket.setSeatNumber(seatNumber);
            ticket.setShowtime(showtime);
            ticket.setUser(user);
            ticket.setBooking(booking);
            ticket.setStatus("BOOKED");
            ticket.setTicketCode("TICKET-" + UUID.randomUUID());

            Ticket savedTicket = bookingService.bookSeat(ticket);
            if (savedTicket != null) {
                resolvedSeats++;
            }
        }

        if (resolvedSeats == seatList.length) {
            pendingOrder.setFulfilled(true);
            pendingTicketOrderRepository.save(pendingOrder);
            return true;
        }

        return false;
    }

    private Showtime resolveShowtime(Long showtimeId, Long movieId) {
        if (showtimeId != null) {
            Showtime showtime = showtimeRepository.findById(showtimeId).orElse(null);
            if (showtime != null) {
                return showtime;
            }
        }

        if (movieId == null) {
            return null;
        }

        Movie movie = movieService.getMovieById(movieId);
        if (movie == null) {
            return null;
        }

        List<Showtime> showtimes = showtimeRepository.findByMovie(movie);
        return showtimes.isEmpty() ? null : showtimes.get(0);
    }
}
