package com.koenig.customer_support_platform.mcp;

import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.service.TicketService;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.extension.ExtendWith(MockitoExtension.class)
@DisplayName("TicketMcpResources")
class TicketMcpResourcesTest {

    @Mock
    private TicketService ticketService;

    private TicketMcpResources ticketMcpResources;

    @BeforeEach
    void setUp() {
        ticketMcpResources = new TicketMcpResources(ticketService);
    }

    private Ticket createTicket(UUID id, String customerName, TicketStatus status, TicketPriority priority, Instant createdAt) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setCustomerName(customerName);
        ticket.setCustomerEmail(customerName.toLowerCase() + "@example.com");
        ticket.setSubject("Subject for " + customerName);
        ticket.setDescription("Description for " + customerName);
        ticket.setCategory(TicketCategory.TECHNICAL);
        ticket.setPriority(priority);
        ticket.setStatus(status);
        ticket.setCreatedAt(createdAt);
        ticket.setUpdatedAt(createdAt);
        return ticket;
    }

    @Nested
    @DisplayName("ticket://queue")
    class TicketQueueTests {

        @Test
        @DisplayName("should include only OPEN, IN_PROGRESS, and ESCALATED tickets")
        void shouldIncludeOnlyOpenInProgressAndEscalatedTickets() {
            // Arrange
            UUID id1 = UUID.randomUUID();
            UUID id2 = UUID.randomUUID();
            UUID id3 = UUID.randomUUID();
            UUID id4 = UUID.randomUUID();
            UUID id5 = UUID.randomUUID();

            Instant now = Instant.now();

            Ticket openTicket = createTicket(id1, "Alice", TicketStatus.OPEN, TicketPriority.MEDIUM, now);
            Ticket inProgressTicket = createTicket(id2, "Bob", TicketStatus.IN_PROGRESS, TicketPriority.HIGH, now);
            Ticket escalatedTicket = createTicket(id3, "Carol", TicketStatus.ESCALATED, TicketPriority.URGENT, now);
            Ticket resolvedTicket = createTicket(id4, "Dave", TicketStatus.RESOLVED, TicketPriority.MEDIUM, now);
            Ticket closedTicket = createTicket(id5, "Eve", TicketStatus.CLOSED, TicketPriority.LOW, now);

            when(ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty()))
                    .thenReturn(List.of(openTicket, inProgressTicket, escalatedTicket, resolvedTicket, closedTicket));

            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicketQueue();

            // Assert
            assertThat(result.contents()).hasSize(1);
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            assertThat(json).contains("Alice");
            assertThat(json).contains("Bob");
            assertThat(json).contains("Carol");
            assertThat(json).doesNotContain("Dave");
            assertThat(json).doesNotContain("Eve");
        }

        @Test
        @DisplayName("should order URGENT first, then oldest createdAt first")
        void shouldOrderUrgentFirstThenOldestCreatedAtFirst() {
            // Arrange
            UUID id1 = UUID.randomUUID(); // MEDIUM, older
            UUID id2 = UUID.randomUUID(); // URGENT, newer
            UUID id3 = UUID.randomUUID(); // HIGH
            UUID id4 = UUID.randomUUID(); // URGENT, older

            Instant baseTime = Instant.parse("2024-01-15T10:00:00Z");

            Ticket t1 = createTicket(id1, "Alice", TicketStatus.OPEN, TicketPriority.MEDIUM, baseTime);
            Ticket t2 = createTicket(id2, "Bob", TicketStatus.OPEN, TicketPriority.URGENT, baseTime.plusSeconds(3600)); // newer
            Ticket t3 = createTicket(id3, "Carol", TicketStatus.OPEN, TicketPriority.HIGH, baseTime.plusSeconds(1800));
            Ticket t4 = createTicket(id4, "Dave", TicketStatus.OPEN, TicketPriority.URGENT, baseTime); // older URGENT

            when(ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty()))
                    .thenReturn(List.of(t1, t2, t3, t4));

            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicketQueue();

            // Assert
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            // Dave (URGENT, oldest) should come first, then Bob (URGENT, newer), then Carol (HIGH), then Alice (MEDIUM)
            int daveIndex = json.indexOf("Dave");
            int bobIndex = json.indexOf("Bob");
            int carolIndex = json.indexOf("Carol");
            int aliceIndex = json.indexOf("Alice");

            assertThat(daveIndex).isLessThan(bobIndex);
            assertThat(bobIndex).isLessThan(carolIndex);
            assertThat(carolIndex).isLessThan(aliceIndex);
        }

        @Test
        @DisplayName("should return empty JSON array when there are no tickets")
        void shouldReturnEmptyJsonArrayWhenThereAreNoTickets() {
            // Arrange
            when(ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty()))
                    .thenReturn(List.of());

            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicketQueue();

            // Assert
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            assertThat(json).isEqualTo("[]");
        }

        @Test
        @DisplayName("should return empty JSON array when no tickets match queue criteria")
        void shouldReturnEmptyJsonArrayWhenNoTicketsMatchQueueCriteria() {
            // Arrange
            UUID id1 = UUID.randomUUID();
            UUID id2 = UUID.randomUUID();

            Instant now = Instant.now();
            Ticket resolvedTicket = createTicket(id1, "Alice", TicketStatus.RESOLVED, TicketPriority.MEDIUM, now);
            Ticket closedTicket = createTicket(id2, "Bob", TicketStatus.CLOSED, TicketPriority.LOW, now);

            when(ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty()))
                    .thenReturn(List.of(resolvedTicket, closedTicket));

            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicketQueue();

            // Assert
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            assertThat(json).isEqualTo("[]");
        }
    }

    @Nested
    @DisplayName("ticket://{id}")
    class SingleTicketTests {

        @Test
        @DisplayName("should return single ticket as JSON")
        void shouldReturnSingleTicketAsJson() {
            // Arrange
            UUID id = UUID.randomUUID();
            Ticket ticket = createTicket(id, "John Doe", TicketStatus.OPEN, TicketPriority.HIGH, Instant.now());
            when(ticketService.findById(id)).thenReturn(ticket);

            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicket(id.toString());

            // Assert
            assertThat(result.contents()).hasSize(1);
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            assertThat(json).contains("John Doe");
            assertThat(json).contains(id.toString());
            assertThat(json).contains("OPEN");
            assertThat(json).contains("HIGH");
            assertThat(json).contains("TECHNICAL");
        }

        @Test
        @DisplayName("should return error JSON for invalid UUID format")
        void shouldReturnErrorJsonForInvalidUuidFormat() {
            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicket("not-a-uuid");

            // Assert
            assertThat(result.contents()).hasSize(1);
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            assertThat(json).contains("error");
            assertThat(json).contains("Invalid UUID format");
            assertThat(json).contains("not-a-uuid");
        }

        @Test
        @DisplayName("should return error JSON for missing ticket")
        void shouldReturnErrorJsonForMissingTicket() {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketService.findById(unknownId)).thenThrow(new TicketNotFoundException(unknownId));

            // Act
            McpSchema.ReadResourceResult result = ticketMcpResources.getTicket(unknownId.toString());

            // Assert
            assertThat(result.contents()).hasSize(1);
            String json = ((McpSchema.TextResourceContents) result.contents().get(0)).text();
            assertThat(json).contains("error");
            assertThat(json).contains("Ticket not found");
            assertThat(json).contains(unknownId.toString());
        }
    }
}
