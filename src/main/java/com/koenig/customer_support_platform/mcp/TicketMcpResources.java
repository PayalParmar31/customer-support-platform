package com.koenig.customer_support_platform.mcp;

import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.service.TicketService;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.ai.mcp.annotation.McpResource;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class TicketMcpResources {

    private final TicketService ticketService;

    public TicketMcpResources(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @McpResource(
        uri = "ticket://queue",
        name = "Ticket Queue",
        title = "Live Ticket Queue",
        description = "JSON of all tickets with status OPEN, IN_PROGRESS, or ESCALATED, ordered by priority (URGENT first) then createdAt (oldest first)",
        mimeType = "application/json"
    )
    public McpSchema.ReadResourceResult getTicketQueue() {
        List<Ticket> allTickets = ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty());

        List<Ticket> queueTickets = allTickets.stream()
                .filter(t -> t.getStatus() == TicketStatus.OPEN
                        || t.getStatus() == TicketStatus.IN_PROGRESS
                        || t.getStatus() == TicketStatus.ESCALATED)
                .sorted(Comparator
                        .comparing((Ticket t) -> t.getPriority(), Comparator.comparingInt(p -> {
                            return switch (p) {
                                case URGENT -> 0;
                                case HIGH -> 1;
                                case MEDIUM -> 2;
                                case LOW -> 3;
                            };
                        }))
                        .thenComparing(Ticket::getCreatedAt))
                .toList();

        List<TicketResponse> responses = queueTickets.stream()
                .map(TicketResponse::fromEntity)
                .toList();

        String json = toJson(responses);
        return McpSchema.ReadResourceResult.builder(List.of(
                McpSchema.TextResourceContents.builder("ticket://queue", json)
                        .mimeType("application/json")
                        .build()
        )).build();
    }

    @McpResource(
        uri = "ticket://{id}",
        name = "Single Ticket",
        title = "Single Ticket by ID",
        description = "Returns a single ticket as JSON by its UUID. Reads live data from TicketService on every request.",
        mimeType = "application/json"
    )
    public McpSchema.ReadResourceResult getTicket(String id) {
        try {
            UUID ticketId = UUID.fromString(id);
            Ticket ticket = ticketService.findById(ticketId);
            TicketResponse response = TicketResponse.fromEntity(ticket);
            String json = toJson(response);
            return McpSchema.ReadResourceResult.builder(List.of(
                    McpSchema.TextResourceContents.builder("ticket://" + id, json)
                            .mimeType("application/json")
                            .build()
            )).build();
        } catch (IllegalArgumentException e) {
            String errorJson = "{\"error\": \"Invalid UUID format: " + id + "\"}";
            return McpSchema.ReadResourceResult.builder(List.of(
                    McpSchema.TextResourceContents.builder("ticket://" + id, errorJson)
                            .mimeType("application/json")
                            .build()
            )).build();
        } catch (TicketNotFoundException e) {
            String errorJson = "{\"error\": \"" + e.getMessage() + "\"}";
            return McpSchema.ReadResourceResult.builder(List.of(
                    McpSchema.TextResourceContents.builder("ticket://" + id, errorJson)
                            .mimeType("application/json")
                            .build()
            )).build();
        }
    }

    private String toJson(Object obj) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                    .writeValueAsString(obj);
        } catch (Exception e) {
            return "{\"error\": \"JSON serialization failed: " + e.getMessage() + "\"}";
        }
    }
}