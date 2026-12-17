package com.koenig.customer_support_platform.mcp;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.TicketResponse;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.service.TicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
@DisplayName("TicketMcpTools")
class TicketMcpToolsTest {

    @Mock
    private TicketService ticketService;

    private TicketMcpTools ticketMcpTools;

    private Ticket sampleTicket;
    private UUID sampleId;

    @BeforeEach
    void setUp() {
        ticketMcpTools = new TicketMcpTools(ticketService);

        sampleId = UUID.randomUUID();
        sampleTicket = new Ticket();
        sampleTicket.setId(sampleId);
        sampleTicket.setCustomerName("John Doe");
        sampleTicket.setCustomerEmail("john@example.com");
        sampleTicket.setSubject("Test subject");
        sampleTicket.setDescription("Test description");
        sampleTicket.setCategory(TicketCategory.TECHNICAL);
        sampleTicket.setPriority(TicketPriority.HIGH);
        sampleTicket.setStatus(TicketStatus.OPEN);
        sampleTicket.setCreatedAt(Instant.parse("2024-01-15T10:00:00Z"));
        sampleTicket.setUpdatedAt(Instant.parse("2024-01-15T10:00:00Z"));
    }

    @Nested
    @DisplayName("create_ticket")
    class CreateTicketTests {

        @Test
        @DisplayName("should delegate to service and return ticket")
        void shouldDelegateToServiceAndReturnTicket() {
            // Arrange
            when(ticketService.create(any(CreateTicketRequest.class))).thenReturn(sampleTicket);

            // Act
            Object result = ticketMcpTools.createTicket(
                    "John Doe",
                    "john@example.com",
                    "Test subject",
                    "Test description",
                    "TECHNICAL",
                    "HIGH"
            );

            // Assert
            assertThat(result).isInstanceOf(TicketResponse.class);
            TicketResponse response = (TicketResponse) result;
            assertThat(response.getId()).isEqualTo(sampleId);
            assertThat(response.getCustomerName()).isEqualTo("John Doe");
            verify(ticketService).create(any(CreateTicketRequest.class));
        }

        @Test
        @DisplayName("should default category to GENERAL when not provided")
        void shouldDefaultCategoryToGeneralWhenNotProvided() {
            // Arrange
            when(ticketService.create(any(CreateTicketRequest.class))).thenReturn(sampleTicket);

            // Act
            Object result = ticketMcpTools.createTicket(
                    "John Doe",
                    "john@example.com",
                    "Test subject",
                    "Test description",
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(TicketResponse.class);
            verify(ticketService).create(argThat(req -> req.getCategory() == TicketCategory.GENERAL));
        }

        @Test
        @DisplayName("should default priority to MEDIUM when not provided")
        void shouldDefaultPriorityToMediumWhenNotProvided() {
            // Arrange
            when(ticketService.create(any(CreateTicketRequest.class))).thenReturn(sampleTicket);

            // Act
            Object result = ticketMcpTools.createTicket(
                    "John Doe",
                    "john@example.com",
                    "Test subject",
                    "Test description",
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(TicketResponse.class);
            verify(ticketService).create(argThat(req -> req.getPriority() == TicketPriority.MEDIUM));
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_CATEGORY", "random"})
        @DisplayName("should return clear error message for invalid category")
        void shouldReturnClearErrorMessageForInvalidCategory(String invalidCategory) {
            // Act
            Object result = ticketMcpTools.createTicket(
                    "John Doe",
                    "john@example.com",
                    "Test subject",
                    "Test description",
                    invalidCategory,
                    "HIGH"
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid category");
            assertThat(error).contains("BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER");
            verify(ticketService, never()).create(any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_PRIORITY", "random"})
        @DisplayName("should return clear error message for invalid priority")
        void shouldReturnClearErrorMessageForInvalidPriority(String invalidPriority) {
            // Act
            Object result = ticketMcpTools.createTicket(
                    "John Doe",
                    "john@example.com",
                    "Test subject",
                    "Test description",
                    "TECHNICAL",
                    invalidPriority
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid priority");
            assertThat(error).contains("LOW, MEDIUM, HIGH, URGENT");
            verify(ticketService, never()).create(any());
        }

        @Test
        @DisplayName("should return error message when service throws exception")
        void shouldReturnErrorMessageWhenServiceThrowsException() {
            // Arrange
            when(ticketService.create(any(CreateTicketRequest.class)))
                    .thenThrow(new RuntimeException("Database error"));

            // Act
            Object result = ticketMcpTools.createTicket(
                    "John Doe",
                    "john@example.com",
                    "Test subject",
                    "Test description",
                    "TECHNICAL",
                    "HIGH"
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error creating ticket:");
        }
    }

    @Nested
    @DisplayName("get_ticket")
    class GetTicketTests {

        @Test
        @DisplayName("should return ticket for valid id")
        void shouldReturnTicketForValidId() {
            // Arrange
            when(ticketService.findById(sampleId)).thenReturn(sampleTicket);

            // Act
            Object result = ticketMcpTools.getTicket(sampleId.toString());

            // Assert
            assertThat(result).isInstanceOf(TicketResponse.class);
            TicketResponse response = (TicketResponse) result;
            assertThat(response.getId()).isEqualTo(sampleId);
        }

        @Test
        @DisplayName("should return clear error message for invalid UUID format")
        void shouldReturnClearErrorMessageForInvalidUuidFormat() {
            // Act
            Object result = ticketMcpTools.getTicket("not-a-uuid");

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid UUID format");
            assertThat(error).contains("not-a-uuid");
            verify(ticketService, never()).findById(any());
        }

        @Test
        @DisplayName("should return clear error message for missing ticket")
        void shouldReturnClearErrorMessageForMissingTicket() {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketService.findById(unknownId)).thenThrow(new TicketNotFoundException(unknownId));

            // Act
            Object result = ticketMcpTools.getTicket(unknownId.toString());

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Ticket not found");
            assertThat(error).contains(unknownId.toString());
        }

        @Test
        @DisplayName("should return clear error message for other exceptions")
        void shouldReturnClearErrorMessageForOtherExceptions() {
            // Arrange
            when(ticketService.findById(sampleId)).thenThrow(new RuntimeException("Database error"));

            // Act
            Object result = ticketMcpTools.getTicket(sampleId.toString());

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error retrieving ticket:");
        }
    }

    @Nested
    @DisplayName("list_tickets")
    class ListTicketsTests {

        @Test
        @DisplayName("should pass filters through to service")
        void shouldPassFiltersThroughToService() {
            // Arrange
            when(ticketService.findAll(any(), any(), any())).thenReturn(List.of(sampleTicket));

            // Act
            Object result = ticketMcpTools.listTickets("OPEN", "HIGH", "TECHNICAL");

            // Assert
            assertThat(result).isInstanceOf(List.class);
            verify(ticketService).findAll(
                    argThat(opt -> opt.isPresent() && opt.get() == TicketStatus.OPEN),
                    argThat(opt -> opt.isPresent() && opt.get() == TicketPriority.HIGH),
                    argThat(opt -> opt.isPresent() && opt.get() == TicketCategory.TECHNICAL)
            );
        }

        @Test
        @DisplayName("should pass empty filters when not provided")
        void shouldPassEmptyFiltersWhenNotProvided() {
            // Arrange
            when(ticketService.findAll(any(), any(), any())).thenReturn(List.of(sampleTicket));

            // Act
            Object result = ticketMcpTools.listTickets(null, null, null);

            // Assert
            assertThat(result).isInstanceOf(List.class);
            verify(ticketService).findAll(
                    argThat(opt -> opt.isEmpty()),
                    argThat(opt -> opt.isEmpty()),
                    argThat(opt -> opt.isEmpty())
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_STATUS"})
        @DisplayName("should return clear error message for invalid status")
        void shouldReturnClearErrorMessageForInvalidStatus(String invalidStatus) {
            // Act
            Object result = ticketMcpTools.listTickets(invalidStatus, null, null);

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid status");
            assertThat(error).contains("OPEN, IN_PROGRESS, RESOLVED, ESCALATED, CLOSED");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_PRIORITY"})
        @DisplayName("should return clear error message for invalid priority")
        void shouldReturnClearErrorMessageForInvalidPriorityInList(String invalidPriority) {
            // Act
            Object result = ticketMcpTools.listTickets(null, invalidPriority, null);

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid priority");
            assertThat(error).contains("LOW, MEDIUM, HIGH, URGENT");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_CATEGORY"})
        @DisplayName("should return clear error message for invalid category")
        void shouldReturnClearErrorMessageForInvalidCategoryInList(String invalidCategory) {
            // Act
            Object result = ticketMcpTools.listTickets(null, null, invalidCategory);

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid category");
            assertThat(error).contains("BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER");
        }
    }

    @Nested
    @DisplayName("update_ticket")
    class UpdateTicketTests {

        @Test
        @DisplayName("should apply partial update")
        void shouldApplyPartialUpdate() {
            // Arrange
            Ticket updated = new Ticket();
            updated.setId(sampleId);
            updated.setCustomerName("John Doe");
            updated.setCustomerEmail("john@example.com");
            updated.setSubject("Test subject");
            updated.setDescription("Test description");
            updated.setCategory(TicketCategory.TECHNICAL);
            updated.setPriority(TicketPriority.HIGH);
            updated.setStatus(TicketStatus.IN_PROGRESS);
            updated.setAssignedTo("Agent Smith");
            updated.setCreatedAt(Instant.parse("2024-01-15T10:00:00Z"));
            updated.setUpdatedAt(Instant.parse("2024-01-15T11:00:00Z"));

            when(ticketService.update(eq(sampleId), any(UpdateTicketRequest.class))).thenReturn(updated);

            // Act
            Object result = ticketMcpTools.updateTicket(
                    sampleId.toString(),
                    "IN_PROGRESS",
                    null,
                    null,
                    "Agent Smith",
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(TicketResponse.class);
            TicketResponse response = (TicketResponse) result;
            assertThat(response.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
            assertThat(response.getAssignedTo()).isEqualTo("Agent Smith");
            verify(ticketService).update(eq(sampleId), any(UpdateTicketRequest.class));
        }

        @Test
        @DisplayName("should return clear error message for invalid UUID")
        void shouldReturnClearErrorMessageForInvalidUuid() {
            // Act
            Object result = ticketMcpTools.updateTicket(
                    "not-a-uuid",
                    "IN_PROGRESS",
                    null,
                    null,
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid UUID format");
            verify(ticketService, never()).update(any(), any());
        }

        @Test
        @DisplayName("should return clear error message for missing ticket")
        void shouldReturnClearErrorMessageForMissingTicketInUpdate() {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketService.update(eq(unknownId), any(UpdateTicketRequest.class)))
                    .thenThrow(new TicketNotFoundException(unknownId));

            // Act
            Object result = ticketMcpTools.updateTicket(
                    unknownId.toString(),
                    "IN_PROGRESS",
                    null,
                    null,
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Ticket not found");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_STATUS"})
        @DisplayName("should return clear error message for invalid status")
        void shouldReturnClearErrorMessageForInvalidStatusInUpdate(String invalidStatus) {
            // Act
            Object result = ticketMcpTools.updateTicket(
                    sampleId.toString(),
                    invalidStatus,
                    null,
                    null,
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid status");
            assertThat(error).contains("OPEN, IN_PROGRESS, RESOLVED, ESCALATED, CLOSED");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_PRIORITY"})
        @DisplayName("should return clear error message for invalid priority")
        void shouldReturnClearErrorMessageForInvalidPriorityInUpdate(String invalidPriority) {
            // Act
            Object result = ticketMcpTools.updateTicket(
                    sampleId.toString(),
                    null,
                    invalidPriority,
                    null,
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid priority");
            assertThat(error).contains("LOW, MEDIUM, HIGH, URGENT");
        }

        @ParameterizedTest
        @ValueSource(strings = {"INVALID", "NOT_A_CATEGORY"})
        @DisplayName("should return clear error message for invalid category")
        void shouldReturnClearErrorMessageForInvalidCategoryInUpdate(String invalidCategory) {
            // Act
            Object result = ticketMcpTools.updateTicket(
                    sampleId.toString(),
                    null,
                    null,
                    invalidCategory,
                    null,
                    null
            );

            // Assert
            assertThat(result).isInstanceOf(String.class);
            String error = (String) result;
            assertThat(error).startsWith("Error: Invalid category");
            assertThat(error).contains("BILLING, TECHNICAL, ACCOUNT, GENERAL, OTHER");
        }

        @Test
        @DisplayName("should have no delete tool")
        void shouldHaveNoDeleteTool() {
            // This is a documentation test - the class simply doesn't have a delete method
            // Assert - verify the class has only the expected methods
            assertThat(TicketMcpTools.class.getDeclaredMethods())
                    .extracting(java.lang.reflect.Method::getName)
                    .doesNotContain("deleteTicket");
        }
    }
}
