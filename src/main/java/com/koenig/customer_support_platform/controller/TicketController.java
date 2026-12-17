package com.koenig.customer_support_platform.controller;

import com.koenig.customer_support_platform.dto.ApiResponse;
import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/tickets")
public class TicketController {
    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TicketResponse>> create(@Valid @RequestBody CreateTicketRequest request) {
        Ticket ticket = ticketService.create(request);
        TicketResponse response = TicketResponse.fromEntity(ticket);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TicketResponse>>> list(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) TicketCategory category) {
        List<Ticket> tickets = ticketService.findAll(
                Optional.ofNullable(status),
                Optional.ofNullable(priority),
                Optional.ofNullable(category)
        );
        List<TicketResponse> responses = tickets.stream()
                .map(TicketResponse::fromEntity)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(responses));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TicketResponse>> getById(@PathVariable UUID id) {
        Ticket ticket = ticketService.findById(id);
        TicketResponse response = TicketResponse.fromEntity(ticket);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<TicketResponse>> update(@PathVariable UUID id,
                                                              @Valid @RequestBody UpdateTicketRequest request) {
        Ticket ticket = ticketService.update(id, request);
        TicketResponse response = TicketResponse.fromEntity(ticket);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        ticketService.delete(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}