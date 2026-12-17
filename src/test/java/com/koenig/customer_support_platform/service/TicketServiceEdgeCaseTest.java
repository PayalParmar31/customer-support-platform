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

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TicketService Edge Case Tests")
class TicketServiceEdgeCaseTest {

    private TicketRepository ticketRepository;
    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        ticketRepository = new TicketRepository();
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

    @Nested
    @DisplayName("create() edge cases")
    class CreateTests {

        @Test
        @DisplayName("should handle emoji and non-Latin text")
        void shouldHandleUnicodeText() {
            CreateTicketRequest request = createValidRequest();
            request.setSubject("Test 🎉 Subject 😀");
            request.setDescription("中文描述と日本語");

            Ticket created = ticketService.create(request);

            assertThat(created.getSubject()).isEqualTo("Test 🎉 Subject 😀");
            assertThat(created.getDescription()).isEqualTo("中文描述と日本語");
        }

        @Test
        @DisplayName("100 concurrent creates lose no records")
        void shouldNotLoseRecordsUnderConcurrentCreates() throws Exception {
            int threadCount = 100;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);
            AtomicInteger createdCount = new AtomicInteger(0);

            for (int i = 0; i < threadCount; i++) {
                final int index = i;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        CreateTicketRequest request = createValidRequest();
                        request.setCustomerName("User " + index);
                        request.setCustomerEmail("user" + index + "@example.com");
                        ticketService.create(request);
                        createdCount.incrementAndGet();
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

            assertThat(createdCount.get()).isEqualTo(threadCount);
            assertThat(ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty())).hasSize(threadCount);
        }
    }

    @Nested
    @DisplayName("update() edge cases")
    class UpdateTests {

        @Test
        @DisplayName("should never change createdAt")
        void shouldNeverChangeCreatedAt() {
            Ticket ticket = new Ticket();
            ticket.setCustomerName("Test User");
            ticket.setCustomerEmail("test@example.com");
            ticket.setSubject("Original Subject");
            ticket.setDescription("Original Description");
            ticket.setCategory(TicketCategory.TECHNICAL);
            ticket.setPriority(TicketPriority.HIGH);
            ticket.setStatus(TicketStatus.OPEN);
            Instant originalCreatedAt = ticket.getCreatedAt();
            ticketRepository.save(ticket);

            UpdateTicketRequest patch = new UpdateTicketRequest();
            patch.setSubject("Updated Subject");

            Ticket updated = ticketService.update(ticket.getId(), patch);

            assertThat(updated.getCreatedAt()).isEqualTo(originalCreatedAt);
        }

        @Test
        @DisplayName("updatedAt never goes backwards under concurrent updates")
        void updatedAtNeverGoesBackwardsUnderConcurrency() throws Exception {
            Ticket ticket = new Ticket();
            ticket.setCustomerName("Test User");
            ticket.setCustomerEmail("test@example.com");
            ticket.setSubject("Original Subject");
            ticket.setDescription("Original Description");
            ticket.setCategory(TicketCategory.TECHNICAL);
            ticket.setPriority(TicketPriority.HIGH);
            ticket.setStatus(TicketStatus.OPEN);
            Instant initialUpdatedAt = ticket.getUpdatedAt();
            ticketRepository.save(ticket);
            UUID id = ticket.getId();

            int threadCount = 20;
            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);

            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        Thread.sleep(1);
                        UpdateTicketRequest patch = new UpdateTicketRequest();
                        patch.setSubject("Update " + System.nanoTime());
                        ticketService.update(id, patch);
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

            Ticket finalTicket = ticketService.findById(id);
            assertThat(finalTicket.getUpdatedAt()).isAfterOrEqualTo(initialUpdatedAt);
        }
    }

    @Nested
    @DisplayName("findAll() edge cases")
    class FindAllTests {

        @Test
        @DisplayName("should handle 200 tickets without error")
        void shouldHandle200Tickets() {
            for (int i = 0; i < 200; i++) {
                Ticket ticket = new Ticket();
                ticket.setCustomerName("User " + i);
                ticket.setCustomerEmail("user" + i + "@example.com");
                ticket.setSubject("Subject " + i);
                ticket.setDescription("Description " + i);
                ticket.setCategory(TicketCategory.GENERAL);
                ticket.setPriority(TicketPriority.MEDIUM);
                ticket.setStatus(TicketStatus.OPEN);
                ticketRepository.save(ticket);
            }

            List<Ticket> all = ticketService.findAll(Optional.empty(), Optional.empty(), Optional.empty());
            assertThat(all).hasSize(200);
        }
    }
}