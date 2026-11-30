package com.parkassist.ticket.service;

import com.parkassist.ticket.entity.Ticket;
import com.parkassist.ticket.repository.TicketRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Service
public class TicketService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneOffset.UTC);
    private final TicketRepository ticketRepository;

    public TicketService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    public Ticket issue() {
        Instant now = Instant.now();
        String ticketNumber = "PA-" + DATE_FORMAT.format(now) + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return ticketRepository.save(new Ticket(ticketNumber));
    }
}
