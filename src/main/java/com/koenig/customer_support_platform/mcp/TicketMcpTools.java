package com.koenig.customer_support_platform.mcp;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.service.TicketService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class TicketMcpTools {

    private final TicketService ticketService;

    public TicketMcpTools(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @McpTool(name = "create_ticket", description = "Create a new support ticket. Returns the newly created ticket with its ID, timestamps, and initial status (OPEN).")
    public Object createTicket(
            @McpToolParam(description = "Customer's full name", required = true) String customerName,
            @McpToolParam(description = "Customer's email address", required = true) String customerEmail,
            @McpToolParam(description = "Brief subject line for the ticket", required = true) String subject,
            @McpToolParam(description = "Detailed description of the issue", required = true) String description,
            @McpToolParam(description = "Ticket category (BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER)", required = false) String category,
            @McpToolParam(description = "Ticket priority (LOW, MEDIUM, HIGH, URGENT)", required = false) String priority) {
        try {
            CreateTicketRequest request = new CreateTicketRequest();
            request.setCustomerName(customerName);
            request.setCustomerEmail(customerEmail);
            request.setSubject(subject);
            request.setDescription(description);

            if (category != null && !category.trim().isEmpty()) {
                try {
                    request.setCategory(TicketCategory.valueOf(category.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid category '" + category + "'. Valid values: BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER";
                }
            } else {
                request.setCategory(TicketCategory.GENERAL);
            }

            if (priority != null && !priority.trim().isEmpty()) {
                try {
                    request.setPriority(TicketPriority.valueOf(priority.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid priority '" + priority + "'. Valid values: LOW, MEDIUM, HIGH, URGENT";
                }
            } else {
                request.setPriority(TicketPriority.MEDIUM);
            }

            TicketResponse response = TicketResponse.fromEntity(ticketService.create(request));
            return response;
        } catch (Exception e) {
            return "Error creating ticket: " + e.getMessage();
        }
    }

    @McpTool(name = "get_ticket", description = "Retrieve a single ticket by its UUID. Returns the full ticket details including status, priority, category, timestamps, and any assigned agent or resolution.")
    public Object getTicket(
            @McpToolParam(description = "Ticket UUID", required = true) String id) {
        try {
            UUID ticketId = UUID.fromString(id);
            TicketResponse response = TicketResponse.fromEntity(ticketService.findById(ticketId));
            return response;
        } catch (IllegalArgumentException e) {
            return "Error: Invalid UUID format '" + id + "'";
        } catch (TicketNotFoundException e) {
            return "Error: " + e.getMessage();
        } catch (Exception e) {
            return "Error retrieving ticket: " + e.getMessage();
        }
    }

    @McpTool(name = "list_tickets", description = "List tickets with optional filtering by status, priority, and category. Returns all matching tickets ordered by creation date (newest first).")
    public Object listTickets(
            @McpToolParam(description = "Filter by status (OPEN, IN_PROGRESS, RESOLVED, ESCALATED, CLOSED)", required = false) String status,
            @McpToolParam(description = "Filter by priority (LOW, MEDIUM, HIGH, URGENT)", required = false) String priority,
            @McpToolParam(description = "Filter by category (BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER)", required = false) String category) {
        try {
            Optional<TicketStatus> statusOpt = Optional.empty();
            if (status != null && !status.trim().isEmpty()) {
                try {
                    statusOpt = Optional.of(TicketStatus.valueOf(status.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid status '" + status + "'. Valid values: OPEN, IN_PROGRESS, RESOLVED, ESCALATED, CLOSED";
                }
            }

            Optional<TicketPriority> priorityOpt = Optional.empty();
            if (priority != null && !priority.trim().isEmpty()) {
                try {
                    priorityOpt = Optional.of(TicketPriority.valueOf(priority.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid priority '" + priority + "'. Valid values: LOW, MEDIUM, HIGH, URGENT";
                }
            }

            Optional<TicketCategory> categoryOpt = Optional.empty();
            if (category != null && !category.trim().isEmpty()) {
                try {
                    categoryOpt = Optional.of(TicketCategory.valueOf(category.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid category '" + category + "'. Valid values: BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER";
                }
            }

            List<TicketResponse> tickets = ticketService.findAll(statusOpt, priorityOpt, categoryOpt).stream()
                    .map(TicketResponse::fromEntity)
                    .toList();
            return tickets;
        } catch (Exception e) {
            return "Error listing tickets: " + e.getMessage();
        }
    }

    @McpTool(name = "update_ticket", description = "Partially update a ticket. Only provided fields will be updated. Returns the updated ticket. Fields: status, priority, category, assignedTo, resolution, customerName, customerEmail, subject, description.")
    public Object updateTicket(
            @McpToolParam(description = "Ticket UUID", required = true) String id,
            @McpToolParam(description = "New status (OPEN, IN_PROGRESS, RESOLVED, ESCALATED, CLOSED)", required = false) String status,
            @McpToolParam(description = "New priority (LOW, MEDIUM, HIGH, URGENT)", required = false) String priority,
            @McpToolParam(description = "New category (BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER)", required = false) String category,
            @McpToolParam(description = "Agent name to assign", required = false) String assignedTo,
            @McpToolParam(description = "Resolution details", required = false) String resolution) {
        try {
            UUID ticketId = UUID.fromString(id);
            UpdateTicketRequest request = new UpdateTicketRequest();

            if (status != null && !status.trim().isEmpty()) {
                try {
                    request.setStatus(TicketStatus.valueOf(status.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid status '" + status + "'. Valid values: OPEN, IN_PROGRESS, RESOLVED, ESCALATED, CLOSED";
                }
            }

            if (priority != null && !priority.trim().isEmpty()) {
                try {
                    request.setPriority(TicketPriority.valueOf(priority.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid priority '" + priority + "'. Valid values: LOW, MEDIUM, HIGH, URGENT";
                }
            }

            if (category != null && !category.trim().isEmpty()) {
                try {
                    request.setCategory(TicketCategory.valueOf(category.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    return "Error: Invalid category '" + category + "'. Valid values: BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER";
                }
            }

            if (assignedTo != null && !assignedTo.trim().isEmpty()) {
                request.setAssignedTo(assignedTo);
            }

            if (resolution != null && !resolution.trim().isEmpty()) {
                request.setResolution(resolution);
            }

            TicketResponse response = TicketResponse.fromEntity(ticketService.update(ticketId, request));
            return response;
        } catch (IllegalArgumentException e) {
            return "Error: Invalid UUID format '" + id + "'";
        } catch (TicketNotFoundException e) {
            return "Error: " + e.getMessage();
        } catch (Exception e) {
            return "Error updating ticket: " + e.getMessage();
        }
    }
}