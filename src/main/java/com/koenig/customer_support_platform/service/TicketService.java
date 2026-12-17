package com.koenig.customer_support_platform.service;

import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.repository.TicketRepository;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TicketService {
    private final TicketRepository ticketRepository;

    public TicketService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    public List<Ticket> findAll(Optional<TicketStatus> status, Optional<TicketPriority> priority, Optional<TicketCategory> category) {
        return ticketRepository.findAll().stream()
                .filter(t -> status.isEmpty() || t.getStatus() == status.get())
                .filter(t -> priority.isEmpty() || t.getPriority() == priority.get())
                .filter(t -> category.isEmpty() || t.getCategory() == category.get())
                .collect(Collectors.toList());
    }

    public Ticket findById(UUID id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> new TicketNotFoundException(id));
    }

    public Ticket create(com.koenig.customer_support_platform.dto.CreateTicketRequest request) {
        Ticket ticket = new Ticket();
        ticket.setCustomerName(request.getCustomerName());
        ticket.setCustomerEmail(request.getCustomerEmail());
        ticket.setSubject(request.getSubject());
        ticket.setDescription(request.getDescription());
        ticket.setCategory(request.getCategory() != null ? request.getCategory() : TicketCategory.GENERAL);
        ticket.setPriority(request.getPriority() != null ? request.getPriority() : TicketPriority.MEDIUM);
        ticket.setStatus(TicketStatus.OPEN);
        return ticketRepository.save(ticket);
    }

    public Ticket update(UUID id, com.koenig.customer_support_platform.dto.UpdateTicketRequest request) {
        Ticket ticket = findById(id);

        if (request.getCustomerName() != null) {
            ticket.setCustomerName(request.getCustomerName());
        }
        if (request.getCustomerEmail() != null) {
            ticket.setCustomerEmail(request.getCustomerEmail());
        }
        if (request.getSubject() != null) {
            ticket.setSubject(request.getSubject());
        }
        if (request.getDescription() != null) {
            ticket.setDescription(request.getDescription());
        }
        if (request.getCategory() != null) {
            ticket.setCategory(request.getCategory());
        }
        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
        }
        if (request.getStatus() != null) {
            ticket.setStatus(request.getStatus());
        }
        if (request.getAssignedTo() != null) {
            ticket.setAssignedTo(request.getAssignedTo());
        }
        if (request.getResolution() != null) {
            ticket.setResolution(request.getResolution());
        }

        ticket.touch();
        return ticketRepository.save(ticket);
    }

    public void delete(UUID id) {
        if (!ticketRepository.existsById(id)) {
            throw new TicketNotFoundException(id);
        }
        ticketRepository.deleteById(id);
    }
}