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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TicketRepository Edge Case Tests")
class TicketRepositoryEdgeCaseTest {

    private TicketRepository repository;

    @BeforeEach
    void setUp() {
        repository = new TicketRepository();
    }

    private Ticket createTicket(String customerName) {
        Ticket ticket = new Ticket();
        ticket.setCustomerName(customerName);
        ticket.setCustomerEmail(customerName.toLowerCase() + "@example.com");
        ticket.setSubject("Subject for " + customerName);
        ticket.setDescription("Description for " + customerName);
        ticket.setCategory(TicketCategory.GENERAL);
        ticket.setPriority(TicketPriority.MEDIUM);
        ticket.setStatus(TicketStatus.OPEN);
        return ticket;
    }

    @Nested
    @DisplayName("Concurrency tests")
    class ConcurrencyTests {

        @Test
        @DisplayName("100 concurrent saves lose no records")
        void shouldNotLoseRecordsUnderConcurrentSaves() throws Exception {
            int threadCount = 100;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);
            AtomicInteger savedCount = new AtomicInteger(0);

            List<Ticket> tickets = IntStream.range(0, threadCount)
                    .mapToObj(i -> createTicket("User " + i))
                    .toList();

            for (int i = 0; i < threadCount; i++) {
                final int index = i;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        repository.save(tickets.get(index));
                        savedCount.incrementAndGet();
                    } catch (Exception e) {
                        // Count will be less than expected
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            doneLatch.await();
            executor.shutdown();

            assertThat(savedCount.get()).isEqualTo(threadCount);
            assertThat(repository.findAll()).hasSize(threadCount);
        }

        @Test
        @DisplayName("concurrent PATCH on one ticket never corrupts it")
        void shouldNotCorruptTicketUnderConcurrentUpdates() throws Exception {
            // Create initial ticket
            Ticket ticket = createTicket("Test User");
            repository.save(ticket);
            UUID id = ticket.getId();

            int threadCount = 50;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);

            for (int i = 0; i < threadCount; i++) {
                final int threadNum = i;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        // Read, modify, save
                        Ticket current = repository.findById(id).orElseThrow();
                        current.setSubject("Updated by thread " + threadNum);
                        current.setDescription("Description from thread " + threadNum);
                        current.touch(); // Update updatedAt
                        repository.save(current);
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            doneLatch.await();
            executor.shutdown();

            // Verify ticket still exists and is valid
            Ticket finalTicket = repository.findById(id).orElseThrow();
            assertThat(finalTicket.getId()).isEqualTo(id);
            assertThat(finalTicket.getCustomerName()).isEqualTo("Test User");
            assertThat(finalTicket.getSubject()).startsWith("Updated by thread ");
            assertThat(finalTicket.getCreatedAt()).isNotNull();
            assertThat(finalTicket.getUpdatedAt()).isNotNull();
        }

        @Test
        @DisplayName("updatedAt never goes backwards")
        void updatedAtNeverGoesBackwards() throws Exception {
            // Create initial ticket
            Ticket ticket = createTicket("Test User");
            repository.save(ticket);
            UUID id = ticket.getId();
            Instant initialUpdatedAt = ticket.getUpdatedAt();

            int threadCount = 20;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);

            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        Thread.sleep(1); // Small delay to ensure time progression
                        Ticket current = repository.findById(id).orElseThrow();
                        current.setSubject("Update " + System.nanoTime());
                        current.touch();
                        repository.save(current);
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();
            doneLatch.await();
            executor.shutdown();

            // Verify updatedAt never went backwards
            Ticket finalTicket = repository.findById(id).orElseThrow();
            assertThat(finalTicket.getUpdatedAt()).isAfterOrEqualTo(initialUpdatedAt);
        }
    }

    @Nested
    @DisplayName("Edge cases for save/find")
    class SaveFindEdgeCases {

        @Test
        @DisplayName("should handle ticket with all fields populated")
        void shouldHandleTicketWithAllFields() {
            Ticket ticket = new Ticket();
            ticket.setCustomerName("Full User");
            ticket.setCustomerEmail("full@example.com");
            ticket.setSubject("Full Subject");
            ticket.setDescription("Full Description");
            ticket.setCategory(TicketCategory.TECHNICAL);
            ticket.setPriority(TicketPriority.URGENT);
            ticket.setStatus(TicketStatus.RESOLVED);
            ticket.setAssignedTo("Agent Smith");
            ticket.setResolution("Fixed the issue");
            ticket.setCreatedAt(Instant.parse("2024-01-15T10:00:00Z"));
            ticket.setUpdatedAt(Instant.parse("2024-01-15T11:00:00Z"));

            Ticket saved = repository.save(ticket);

            assertThat(saved).isSameAs(ticket);
            Ticket found = repository.findById(saved.getId()).orElseThrow();
            assertThat(found.getAssignedTo()).isEqualTo("Agent Smith");
            assertThat(found.getResolution()).isEqualTo("Fixed the issue");
            assertThat(found.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        }

        @Test
        @DisplayName("should handle null assignedTo and resolution")
        void shouldHandleNullAssignedToAndResolution() {
            Ticket ticket = createTicket("Test User");
            ticket.setAssignedTo(null);
            ticket.setResolution(null);

            Ticket saved = repository.save(ticket);
            Ticket found = repository.findById(saved.getId()).orElseThrow();

            assertThat(found.getAssignedTo()).isNull();
            assertThat(found.getResolution()).isNull();
        }
    }
}