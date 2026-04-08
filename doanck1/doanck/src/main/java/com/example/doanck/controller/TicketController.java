package com.example.doanck.controller;

import com.example.doanck.model.Ticket;
import com.example.doanck.model.User;
import com.example.doanck.service.PendingTicketOrderService;
import com.example.doanck.service.TicketService;
import com.example.doanck.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;
import java.util.List;

@Controller
public class TicketController {

    @Autowired
    private TicketService ticketService;

    @Autowired
    private UserService userService;

    @Autowired
    private PendingTicketOrderService pendingTicketOrderService;

    @GetMapping({"/tickets", "/my-tickets"})
    public String myTickets(Model model, Principal principal) {

        if (principal == null) {
            return "redirect:/login";
        }

        User user = userService.findByUsername(principal.getName());
        pendingTicketOrderService.fulfillPendingOrdersForUser(principal.getName());
        List<Ticket> tickets = user != null
                ? ticketService.getTicketsByUser(user)
                : ticketService.getTicketsByUsername(principal.getName());

        model.addAttribute("tickets", tickets);
        model.addAttribute("username", user != null ? user.getUsername() : principal.getName());

        return "my-tickets";
    }
}
