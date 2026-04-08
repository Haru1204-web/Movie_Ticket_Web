package com.example.doanck.service;

import com.example.doanck.model.Showtime;
import com.example.doanck.model.Ticket;
import com.example.doanck.model.User;
import com.example.doanck.repository.TicketRepository;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class TicketService {

    private static final double DEFAULT_TICKET_PRICE = 100000;

    private static final Pattern CODE_PATTERN = Pattern.compile("Code:([^|]+)");
    private static final Pattern SEAT_PATTERN = Pattern.compile("Seat:([^|]+)");
    private static final Pattern SHOWTIME_PATTERN = Pattern.compile("Showtime:([^|]+)");

    @Autowired
    private TicketRepository ticketRepository;

    public List<Ticket> getAllTickets(){
        return ticketRepository.findAll();
    }

    public List<Ticket> getAdminTicketHistory() {
        return ticketRepository.findAll().stream()
                .sorted(
                        Comparator.comparing(
                                        this::resolveHistoryTime,
                                        Comparator.nullsLast(Comparator.naturalOrder()))
                                .reversed()
                                .thenComparing(
                                        Ticket::getId,
                                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public Ticket getTicketById(Long id){
        return ticketRepository.findById(id).orElse(null);
    }

    public Ticket saveTicket(Ticket ticket){
        return ticketRepository.save(ticket);
    }

    public List<Ticket> getTicketsByUser(User user){
        return ticketRepository.findByUser(user);
    }

    public List<Ticket> getTicketsByUsername(String username){
        return ticketRepository.findByUserUsernameOrderByIdDesc(username);
    }

    public List<Ticket> getTicketsByShowtime(Showtime showtime){
        return ticketRepository.findByShowtime(showtime);
    }

    public long countSoldTickets() {
        return ticketRepository.countByStatusIn(List.of("BOOKED", "CHECKED_IN"));
    }

    public long countCheckedInTickets() {
        return ticketRepository.countByStatusIn(List.of("CHECKED_IN"));
    }

    public long countBookedTickets() {
        return ticketRepository.countByStatusIn(List.of("BOOKED"));
    }

    public double getSoldTicketRevenue() {
        return countSoldTickets() * DEFAULT_TICKET_PRICE;
    }

    public Ticket getTicketByCode(String ticketCode) {
        if (ticketCode == null || ticketCode.isBlank()) {
            return null;
        }

        return ticketRepository.findByTicketCode(ticketCode.trim()).orElse(null);
    }

    public Ticket resolveTicketFromScanValue(String scanValue) {
        if (scanValue == null || scanValue.isBlank()) {
            return null;
        }

        String normalizedValue = scanValue.trim();

        Ticket directTicket = getTicketByCode(normalizedValue);
        if (directTicket != null) {
            return directTicket;
        }

        String extractedCode = extractValue(normalizedValue, CODE_PATTERN);
        if (extractedCode != null) {
            Ticket ticketByCode = getTicketByCode(extractedCode);
            if (ticketByCode != null) {
                return ticketByCode;
            }
        }

        String seatNumber = extractValue(normalizedValue, SEAT_PATTERN);
        String showtimeValue = extractValue(normalizedValue, SHOWTIME_PATTERN);

        if (seatNumber == null) {
            return null;
        }

        if (showtimeValue == null || showtimeValue.equalsIgnoreCase("N/A")) {
            return ticketRepository
                    .findTopBySeatNumberAndShowtimeIsNullOrderByIdDesc(seatNumber.trim())
                    .orElse(null);
        }

        try {
            Long showtimeId = Long.parseLong(showtimeValue.trim());
            return ticketRepository
                    .findTopBySeatNumberAndShowtimeIdOrderByIdDesc(seatNumber.trim(), showtimeId)
                    .orElse(null);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public CheckInResult checkInByScanValue(String scanValue) {
        Ticket ticket = resolveTicketFromScanValue(scanValue);

        if (ticket == null) {
            return new CheckInResult(false, "Không tìm thấy vé từ mã QR hoặc mã vé.", null);
        }

        if ("CHECKED_IN".equalsIgnoreCase(ticket.getStatus())) {
            return new CheckInResult(false, "Vé này đã được check-in trước đó.", ticket);
        }

        ticket.setStatus("CHECKED_IN");
        Ticket savedTicket = ticketRepository.save(ticket);
        return new CheckInResult(true, "Check-in vé thành công.", savedTicket);
    }

    private String extractValue(String input, Pattern pattern) {
        Matcher matcher = pattern.matcher(input);
        if (!matcher.find()) {
            return null;
        }

        String value = matcher.group(1);
        return value != null ? value.trim() : null;
    }

    public record CheckInResult(boolean success, String message, Ticket ticket) {
    }

    private LocalDateTime resolveHistoryTime(Ticket ticket) {
        if (ticket == null) {
            return null;
        }

        if (ticket.getBooking() != null && ticket.getBooking().getBookingTime() != null) {
            return ticket.getBooking().getBookingTime();
        }

        if (ticket.getShowtime() != null) {
            return ticket.getShowtime().getStartTime();
        }

        return null;
    }

}
