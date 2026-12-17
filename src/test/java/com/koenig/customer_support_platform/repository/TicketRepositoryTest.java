package com.koenig.customer_support_platform.repository;

import com.koenig.customer_support_platform.entity.Ticket;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.TicketStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class TicketRepositoryTest {

    private TicketRepository repository;

    @BeforeEach
    void setUp() {
        repository = new TicketRepository();
    }

    private Ticket createTicket() {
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
    @DisplayName("save()")
    class SaveTests {

        @Test
        @DisplayName("should store a ticket and return it")
        void shouldStoreTicketAndReturnIt() {
            // Arrange
            Ticket ticket = createTicket();

            // Act
            Ticket saved = repository.save(ticket);

            // Assert
            assertThat(saved).isSameAs(ticket);
            assertThat(repository.findById(ticket.getId())).contains(ticket);
        }

        @Test
        @DisplayName("should overwrite existing ticket when saving with same id")
        void shouldOverwriteExistingTicketWhenSavingWithSameId() {
            // Arrange
            Ticket original = createTicket();
            repository.save(original);

            Ticket updated = new Ticket();
            updated.setId(original.getId());
            updated.setCustomerName("Jane Doe");
            updated.setCustomerEmail("jane@example.com");
            updated.setSubject("Updated subject");
            updated.setDescription("Updated description");
            updated.setCategory(TicketCategory.BILLING);
            updated.setPriority(TicketPriority.LOW);
            updated.setStatus(TicketStatus.RESOLVED);
            updated.setCreatedAt(original.getCreatedAt());
            updated.setUpdatedAt(Instant.now());

            // Act
            Ticket saved = repository.save(updated);

            // Assert
            assertThat(saved).isSameAs(updated);
            Optional<Ticket> found = repository.findById(original.getId());
            assertThat(found).isPresent();
            assertThat(found.get().getCustomerName()).isEqualTo("Jane Doe");
            assertThat(found.get().getCategory()).isEqualTo(TicketCategory.BILLING);
            assertThat(found.get().getPriority()).isEqualTo(TicketPriority.LOW);
            assertThat(found.get().getStatus()).isEqualTo(TicketStatus.RESOLVED);
        }
    }

    @Nested
    @DisplayName("findById()")
    class FindByIdTests {

        @Test
        @DisplayName("should return ticket when it exists")
        void shouldReturnTicketWhenExists() {
            // Arrange
            Ticket ticket = createTicket();
            repository.save(ticket);

            // Act
            Optional<Ticket> found = repository.findById(ticket.getId());

            // Assert
            assertThat(found).isPresent();
            assertThat(found.get()).isSameAs(ticket);
        }

        @Test
        @DisplayName("should return empty for unknown id")
        void shouldReturnEmptyForUnknownId() {
            // Arrange
            UUID unknownId = UUID.randomUUID();

            // Act
            Optional<Ticket> found = repository.findById(unknownId);

            // Assert
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("findAll()")
    class FindAllTests {

        @Test
        @DisplayName("should return all tickets")
        void shouldReturnAllTickets() {
            // Arrange
            Ticket ticket1 = createTicket();
            Ticket ticket2 = createTicket();
            ticket2.setCustomerName("Jane Smith");
            ticket2.setCustomerEmail("jane@example.com");
            repository.save(ticket1);
            repository.save(ticket2);

            // Act
            Collection<Ticket> all = repository.findAll();

            // Assert
            assertThat(all).hasSize(2);
            assertThat(all).containsExactlyInAnyOrder(ticket1, ticket2);
        }

        @Test
        @DisplayName("should return empty list when store is empty")
        void shouldReturnEmptyListWhenStoreIsEmpty() {
            // Act
            Collection<Ticket> all = repository.findAll();

            // Assert
            assertThat(all).isEmpty();
        }
    }

    @Nested
    @DisplayName("deleteById()")
    class DeleteByIdTests {

        @Test
        @DisplayName("should remove ticket so findById no longer returns it")
        void shouldRemoveTicketSoFindByIdNoLongerReturnsIt() {
            // Arrange
            Ticket ticket = createTicket();
            repository.save(ticket);
            UUID id = ticket.getId();

            // Act
            repository.deleteById(id);

            // Assert
            assertThat(repository.findById(id)).isEmpty();
            assertThat(repository.findAll()).isEmpty();
        }

        @Test
        @DisplayName("should not throw when deleting unknown id")
        void shouldNotThrowWhenDeletingUnknownId() {
            // Arrange
            UUID unknownId = UUID.randomUUID();

            // Act & Assert
            assertThatCode(() -> repository.deleteById(unknownId)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("existsById()")
    class ExistsByIdTests {

        @Test
        @DisplayName("should return true for existing id")
        void shouldReturnTrueForExistingId() {
            // Arrange
            Ticket ticket = createTicket();
            repository.save(ticket);

            // Act
            boolean exists = repository.existsById(ticket.getId());

            // Assert
            assertThat(exists).isTrue();
        }

        @Test
        @DisplayName("should return false for unknown id")
        void shouldReturnFalseForUnknownId() {
            // Arrange
            UUID unknownId = UUID.randomUUID();

            // Act
            boolean exists = repository.existsById(unknownId);

            // Assert
            assertThat(exists).isFalse();
        }
    }
}
