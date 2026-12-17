package com.koenig.customer_support_platform.service;

import com.koenig.customer_support_platform.dto.CreateTicketRequest;
import com.koenig.customer_support_platform.dto.UpdateTicketRequest;
import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.extension.ExtendWith(MockitoExtension.class)
@DisplayName("TicketService")
class TicketServiceTest {

    @Mock
    private TicketRepository ticketRepository;

    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        ticketService = new TicketService(ticketRepository);
    }

    private CreateTicketRequest createValidRequest() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setCustomerName("John Doe");
        request.setCustomerEmail("john@example.com");
        request.setSubject("Test subject");
        request.setDescription("Test description");
        request.setCategory(TicketCategory.TECHNICAL);
        request.setPriority(TicketPriority.HIGH);
        return request;
    }

    private Ticket createSavedTicket() {
        Ticket ticket = new Ticket();
        ticket.setCustomerName("John Doe");
        ticket.setCustomerEmail("john@example.com");
        ticket.setSubject("Test subject");
        ticket.setDescription("Test description");
        ticket.setCategory(TicketCategory.TECHNICAL);
        ticket.setPriority(TicketPriority.HIGH);
        ticket.setStatus(TicketStatus.OPEN);
        return ticket;
    }

    @Nested
    @DisplayName("create()")
    class CreateTests {

        @Test
        @DisplayName("should return a ticket with generated UUID id")
        void shouldReturnTicketWithGeneratedUuidId() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            Ticket created = ticketService.create(request);

            // Assert
            assertThat(created.getId()).isNotNull();
            assertThat(created.getId()).isInstanceOf(UUID.class);
        }

        @Test
        @DisplayName("should default status to OPEN when not provided")
        void shouldDefaultStatusToOpenWhenNotProvided() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            Ticket created = ticketService.create(request);

            // Assert
            assertThat(created.getStatus()).isEqualTo(TicketStatus.OPEN);
        }

        @Test
        @DisplayName("should default priority to MEDIUM when not provided")
        void shouldDefaultPriorityToMediumWhenNotProvided() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setPriority(null);
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            Ticket created = ticketService.create(request);

            // Assert
            assertThat(created.getPriority()).isEqualTo(TicketPriority.MEDIUM);
        }

        @Test
        @DisplayName("should default category to GENERAL when not provided")
        void shouldDefaultCategoryToGeneralWhenNotProvided() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setCategory(null);
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            Ticket created = ticketService.create(request);

            // Assert
            assertThat(created.getCategory()).isEqualTo(TicketCategory.GENERAL);
        }

        @Test
        @DisplayName("should keep provided priority")
        void shouldKeepProvidedPriority() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setPriority(TicketPriority.URGENT);
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            Ticket created = ticketService.create(request);

            // Assert
            assertThat(created.getPriority()).isEqualTo(TicketPriority.URGENT);
        }

        @Test
        @DisplayName("should keep provided category")
        void shouldKeepProvidedCategory() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            request.setCategory(TicketCategory.BILLING);
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            Ticket created = ticketService.create(request);

            // Assert
            assertThat(created.getCategory()).isEqualTo(TicketCategory.BILLING);
        }

        @Test
        @DisplayName("should set createdAt and updatedAt")
        void shouldSetCreatedAtAndUpdatedAt() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));
            Instant before = Instant.now();

            // Act
            Ticket created = ticketService.create(request);
            Instant after = Instant.now();

            // Assert
            assertThat(created.getCreatedAt()).isNotNull();
            assertThat(created.getUpdatedAt()).isNotNull();
            assertThat(created.getCreatedAt()).isBetween(before, after);
            assertThat(created.getUpdatedAt()).isBetween(before, after);
        }

        @Test
        @DisplayName("should call repository.save exactly once")
        void shouldCallRepositorySaveExactlyOnce() {
            // Arrange
            CreateTicketRequest request = createValidRequest();
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            ticketService.create(request);

            // Assert
            verify(ticketRepository, times(1)).save(any(Ticket.class));
        }
    }

    @Nested
    @DisplayName("findById()")
    class FindByIdTests {

        @Test
        @DisplayName("should return ticket when found")
        void shouldReturnTicketWhenFound() {
            // Arrange
            Ticket ticket = createSavedTicket();
            UUID id = ticket.getId();
            when(ticketRepository.findById(id)).thenReturn(Optional.of(ticket));

            // Act
            Ticket found = ticketService.findById(id);

            // Assert
            assertThat(found).isSameAs(ticket);
        }

        @Test
        @DisplayName("should throw TicketNotFoundException for unknown id")
        void shouldThrowTicketNotFoundExceptionForUnknownId() {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketRepository.findById(unknownId)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> ticketService.findById(unknownId))
                    .isInstanceOf(TicketNotFoundException.class)
                    .hasMessageContaining(unknownId.toString());
        }
    }

    @Nested
    @DisplayName("findAll() with filters")
    class FindAllTests {

        private List<Ticket> createSampleTickets() {
            Ticket t1 = new Ticket();
            t1.setCustomerName("Alice");
            t1.setCustomerEmail("alice@example.com");
            t1.setSubject("Subject 1");
            t1.setDescription("Desc 1");
            t1.setCategory(TicketCategory.TECHNICAL);
            t1.setPriority(TicketPriority.HIGH);
            t1.setStatus(TicketStatus.OPEN);

            Ticket t2 = new Ticket();
            t2.setCustomerName("Bob");
            t2.setCustomerEmail("bob@example.com");
            t2.setSubject("Subject 2");
            t2.setDescription("Desc 2");
            t2.setCategory(TicketCategory.BILLING);
            t2.setPriority(TicketPriority.MEDIUM);
            t2.setStatus(TicketStatus.IN_PROGRESS);

            Ticket t3 = new Ticket();
            t3.setCustomerName("Carol");
            t3.setCustomerEmail("carol@example.com");
            t3.setSubject("Subject 3");
            t3.setDescription("Desc 3");
            t3.setCategory(TicketCategory.TECHNICAL);
            t3.setPriority(TicketPriority.URGENT);
            t3.setStatus(TicketStatus.RESOLVED);

            return List.of(t1, t2, t3);
        }

        @Test
        @DisplayName("should return all tickets when no filters given")
        void shouldReturnAllTicketsWhenNoFiltersGiven() {
            // Arrange
            List<Ticket> tickets = createSampleTickets();
            when(ticketRepository.findAll()).thenReturn(tickets);

            // Act
            List<Ticket> result = ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty());

            // Assert
            assertThat(result).hasSize(3);
            assertThat(result).containsExactlyElementsOf(tickets);
        }

        @Test
        @DisplayName("should filter by status only")
        void shouldFilterByStatusOnly() {
            // Arrange
            List<Ticket> tickets = createSampleTickets();
            when(ticketRepository.findAll()).thenReturn(tickets);

            // Act
            List<Ticket> result = ticketService.findAll(Optional.of(TicketStatus.OPEN), Optional.empty(), Optional.empty());

            // Assert
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getStatus()).isEqualTo(TicketStatus.OPEN);
        }

        @Test
        @DisplayName("should filter by priority only")
        void shouldFilterByPriorityOnly() {
            // Arrange
            List<Ticket> tickets = createSampleTickets();
            when(ticketRepository.findAll()).thenReturn(tickets);

            // Act
            List<Ticket> result = ticketService.findAll(Optional.empty(), Optional.of(TicketPriority.URGENT), Optional.empty());

            // Assert
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getPriority()).isEqualTo(TicketPriority.URGENT);
        }

        @Test
        @DisplayName("should filter by category only")
        void shouldFilterByCategoryOnly() {
            // Arrange
            List<Ticket> tickets = createSampleTickets();
            when(ticketRepository.findAll()).thenReturn(tickets);

            // Act
            List<Ticket> result = ticketService.findAll(Optional.empty(), Optional.empty(), Optional.of(TicketCategory.BILLING));

            // Assert
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getCategory()).isEqualTo(TicketCategory.BILLING);
        }

        @Test
        @DisplayName("should apply several filters together")
        void shouldApplySeveralFiltersTogether() {
            // Arrange
            List<Ticket> tickets = createSampleTickets();
            when(ticketRepository.findAll()).thenReturn(tickets);

            // Act
            List<Ticket> result = ticketService.findAll(
                    Optional.of(TicketStatus.OPEN),
                    Optional.of(TicketPriority.HIGH),
                    Optional.of(TicketCategory.TECHNICAL)
            );

            // Assert
            assertThat(result).hasSize(1);
            assertThat(result.get(0).getStatus()).isEqualTo(TicketStatus.OPEN);
            assertThat(result.get(0).getPriority()).isEqualTo(TicketPriority.HIGH);
            assertThat(result.get(0).getCategory()).isEqualTo(TicketCategory.TECHNICAL);
        }

        @Test
        @DisplayName("should return empty list when nothing matches")
        void shouldReturnEmptyListWhenNothingMatches() {
            // Arrange
            List<Ticket> tickets = createSampleTickets();
            when(ticketRepository.findAll()).thenReturn(tickets);

            // Act
            List<Ticket> result = ticketService.findAll(
                    Optional.of(TicketStatus.CLOSED),
                    Optional.of(TicketPriority.LOW),
                    Optional.of(TicketCategory.ACCOUNT)
            );

            // Assert
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("update()")
    class UpdateTests {

        @Test
        @DisplayName("should update only non-null fields from patch")
        void shouldUpdateOnlyNonNullFieldsFromPatch() {
            // Arrange
            Ticket existing = createSavedTicket();
            UUID id = existing.getId();
            Instant originalCreatedAt = existing.getCreatedAt();
            Instant originalUpdatedAt = existing.getUpdatedAt();

            when(ticketRepository.findById(id)).thenReturn(Optional.of(existing));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTicketRequest patch = new UpdateTicketRequest();
            patch.setSubject("Updated subject");
            patch.setDescription("Updated description");
            patch.setStatus(TicketStatus.IN_PROGRESS);

            // Act
            Ticket updated = ticketService.update(id, patch);

            // Assert
            assertThat(updated.getSubject()).isEqualTo("Updated subject");
            assertThat(updated.getDescription()).isEqualTo("Updated description");
            assertThat(updated.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
            // Unchanged fields
            assertThat(updated.getCustomerName()).isEqualTo("John Doe");
            assertThat(updated.getCustomerEmail()).isEqualTo("john@example.com");
            assertThat(updated.getCategory()).isEqualTo(TicketCategory.TECHNICAL);
            assertThat(updated.getPriority()).isEqualTo(TicketPriority.HIGH);
            assertThat(updated.getAssignedTo()).isNull();
            assertThat(updated.getResolution()).isNull();
        }

        @Test
        @DisplayName("should leave untouched fields unchanged")
        void shouldLeaveUntouchedFieldsUnchanged() {
            // Arrange
            Ticket existing = createSavedTicket();
            UUID id = existing.getId();
            when(ticketRepository.findById(id)).thenReturn(Optional.of(existing));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTicketRequest patch = new UpdateTicketRequest();
            patch.setAssignedTo("Agent Smith");

            // Act
            Ticket updated = ticketService.update(id, patch);

            // Assert
            assertThat(updated.getAssignedTo()).isEqualTo("Agent Smith");
            assertThat(updated.getCustomerName()).isEqualTo("John Doe");
            assertThat(updated.getCustomerEmail()).isEqualTo("john@example.com");
            assertThat(updated.getSubject()).isEqualTo("Test subject");
            assertThat(updated.getDescription()).isEqualTo("Test description");
            assertThat(updated.getCategory()).isEqualTo(TicketCategory.TECHNICAL);
            assertThat(updated.getPriority()).isEqualTo(TicketPriority.HIGH);
            assertThat(updated.getStatus()).isEqualTo(TicketStatus.OPEN);
            assertThat(updated.getResolution()).isNull();
        }

        @Test
        @DisplayName("should never change id or createdAt")
        void shouldNeverChangeIdOrCreatedAt() {
            // Arrange
            Ticket existing = createSavedTicket();
            UUID id = existing.getId();
            Instant originalCreatedAt = existing.getCreatedAt();
            when(ticketRepository.findById(id)).thenReturn(Optional.of(existing));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTicketRequest patch = new UpdateTicketRequest();
            patch.setCustomerName("New Name");
            patch.setSubject("New Subject");

            // Act
            Ticket updated = ticketService.update(id, patch);

            // Assert
            assertThat(updated.getId()).isEqualTo(id);
            assertThat(updated.getCreatedAt()).isEqualTo(originalCreatedAt);
        }

        @Test
        @DisplayName("should refresh updatedAt")
        void shouldRefreshUpdatedAt() {
            // Arrange
            Ticket existing = createSavedTicket();
            UUID id = existing.getId();
            Instant originalUpdatedAt = existing.getUpdatedAt();
            when(ticketRepository.findById(id)).thenReturn(Optional.of(existing));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateTicketRequest patch = new UpdateTicketRequest();
            patch.setSubject("Updated subject");

            // Act
            Ticket updated = ticketService.update(id, patch);

            // Assert
            assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(originalUpdatedAt);
        }

        @Test
        @DisplayName("should throw TicketNotFoundException for unknown id")
        void shouldThrowTicketNotFoundExceptionForUnknownId() {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketRepository.findById(unknownId)).thenReturn(Optional.empty());
            UpdateTicketRequest patch = new UpdateTicketRequest();
            patch.setSubject("Updated");

            // Act & Assert
            assertThatThrownBy(() -> ticketService.update(unknownId, patch))
                    .isInstanceOf(TicketNotFoundException.class)
                    .hasMessageContaining(unknownId.toString());

            verify(ticketRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("delete()")
    class DeleteTests {

        @Test
        @DisplayName("should delete existing ticket")
        void shouldDeleteExistingTicket() {
            // Arrange
            UUID id = UUID.randomUUID();
            when(ticketRepository.existsById(id)).thenReturn(true);

            // Act
            ticketService.delete(id);

            // Assert
            verify(ticketRepository).deleteById(id);
        }

        @Test
        @DisplayName("should throw TicketNotFoundException for unknown id and never call deleteById")
        void shouldThrowTicketNotFoundExceptionForUnknownIdAndNeverCallDeleteById() {
            // Arrange
            UUID unknownId = UUID.randomUUID();
            when(ticketRepository.existsById(unknownId)).thenReturn(false);

            // Act & Assert
            assertThatThrownBy(() -> ticketService.delete(unknownId))
                    .isInstanceOf(TicketNotFoundException.class)
                    .hasMessageContaining(unknownId.toString());

            verify(ticketRepository, never()).deleteById(any());
        }
    }
}
