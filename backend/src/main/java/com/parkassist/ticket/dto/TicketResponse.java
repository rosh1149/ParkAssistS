package com.parkassist.ticket.dto;

import java.time.Instant;
import java.util.UUID;

public record TicketResponse(UUID id, String ticketNumber, Instant issuedAt) {
}
