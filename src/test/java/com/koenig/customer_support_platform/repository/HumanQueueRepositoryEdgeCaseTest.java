package com.koenig.customer_support_platform.repository;

import com.koenig.customer_support_platform.entity.EscalationReason;
import com.koenig.customer_support_platform.entity.HumanQueueItem;
import com.koenig.customer_support_platform.entity.QueueStatus;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HumanQueueRepository Edge Case Tests")
class HumanQueueRepositoryEdgeCaseTest {

    private HumanQueueRepository repository;

    @BeforeEach
    void setUp() {
        repository = new HumanQueueRepository();
    }

    private HumanQueueItem createQueueItem(UUID ticketId, TicketPriority priority) {
        HumanQueueItem item = new HumanQueueItem();
        item.setTicketId(ticketId);
        item.setPriority(priority);
        item.setCategory(TicketCategory.TECHNICAL);
        item.setReason(EscalationReason.URGENT_PRIORITY);
        item.setSentiment("frustrated");
        item.setCustomerName("Test User");
        item.setCustomerEmail("test@example.com");
        item.setSubject("Test subject");
        item.setSummary("Test summary");
        item.setRecommendedNextAction("Escalate to human");
        item.setStatus(QueueStatus.WAITING);
        return item;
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

            List<HumanQueueItem> items = java.util.stream.IntStream.range(0, threadCount)
                    .mapToObj(i -> createQueueItem(UUID.randomUUID(), TicketPriority.MEDIUM))
                    .toList();

            for (int i = 0; i < threadCount; i++) {
                final int index = i;
                executor.submit(() -> {
                    try {
                        startLatch.await();
                        repository.save(items.get(index));
                        savedCount.incrementAndGet();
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

            assertThat(savedCount.get()).isEqualTo(threadCount);
            assertThat(repository.findAll()).hasSize(threadCount);
        }
    }

    @Nested
    @DisplayName("existsActiveByTicketId edge cases")
    class ExistsActiveTests {

        @Test
        @DisplayName("should return true for WAITING status")
        void shouldReturnTrueForWaiting() {
            UUID ticketId = UUID.randomUUID();
            HumanQueueItem item = createQueueItem(ticketId, TicketPriority.HIGH);
            item.setStatus(QueueStatus.WAITING);
            repository.save(item);

            assertThat(repository.existsActiveByTicketId(ticketId)).isTrue();
        }

        @Test
        @DisplayName("should return true for CLAIMED status")
        void shouldReturnTrueForClaimed() {
            UUID ticketId = UUID.randomUUID();
            HumanQueueItem item = createQueueItem(ticketId, TicketPriority.HIGH);
            item.setStatus(QueueStatus.CLAIMED);
            repository.save(item);

            assertThat(repository.existsActiveByTicketId(ticketId)).isTrue();
        }

        @Test
        @DisplayName("should return false for DONE status")
        void shouldReturnFalseForDone() {
            UUID ticketId = UUID.randomUUID();
            HumanQueueItem item = createQueueItem(ticketId, TicketPriority.HIGH);
            item.setStatus(QueueStatus.DONE);
            repository.save(item);

            assertThat(repository.existsActiveByTicketId(ticketId)).isFalse();
        }

        @Test
        @DisplayName("should return false for unknown ticketId")
        void shouldReturnFalseForUnknownTicketId() {
            assertThat(repository.existsActiveByTicketId(UUID.randomUUID())).isFalse();
        }
    }

    @Nested
    @DisplayName("findWaitingAndClaimedOrdered edge cases")
    class OrderingTests {

        @Test
        @DisplayName("should order by priority then enqueuedAt")
        void shouldOrderByPriorityThenEnqueuedAt() {
            Instant baseTime = Instant.parse("2024-01-15T10:00:00Z");

            HumanQueueItem low1 = createQueueItem(UUID.randomUUID(), TicketPriority.LOW);
            low1.setEnqueuedAt(baseTime);

            HumanQueueItem high1 = createQueueItem(UUID.randomUUID(), TicketPriority.HIGH);
            high1.setEnqueuedAt(baseTime.plusSeconds(100)); // newer

            HumanQueueItem urgent1 = createQueueItem(UUID.randomUUID(), TicketPriority.URGENT);
            urgent1.setEnqueuedAt(baseTime.plusSeconds(200)); // newest

            HumanQueueItem high2 = createQueueItem(UUID.randomUUID(), TicketPriority.HIGH);
            high2.setEnqueuedAt(baseTime); // older high

            HumanQueueItem medium1 = createQueueItem(UUID.randomUUID(), TicketPriority.MEDIUM);
            medium1.setEnqueuedAt(baseTime);

            repository.save(low1);
            repository.save(high1);
            repository.save(urgent1);
            repository.save(high2);
            repository.save(medium1);

            List<HumanQueueItem> ordered = repository.findWaitingAndClaimedOrdered();

            assertThat(ordered).hasSize(5);
            // URGENT first (only one)
            assertThat(ordered.get(0).getPriority()).isEqualTo(TicketPriority.URGENT);
            // HIGH next, older first
            assertThat(ordered.get(1).getPriority()).isEqualTo(TicketPriority.HIGH);
            assertThat(ordered.get(1).getEnqueuedAt()).isEqualTo(baseTime);
            assertThat(ordered.get(2).getPriority()).isEqualTo(TicketPriority.HIGH);
            assertThat(ordered.get(2).getEnqueuedAt()).isEqualTo(baseTime.plusSeconds(100));
            // MEDIUM
            assertThat(ordered.get(3).getPriority()).isEqualTo(TicketPriority.MEDIUM);
            // LOW
            assertThat(ordered.get(4).getPriority()).isEqualTo(TicketPriority.LOW);
        }

        @Test
        @DisplayName("should exclude DONE items")
        void shouldExcludeDoneItems() {
            HumanQueueItem waiting = createQueueItem(UUID.randomUUID(), TicketPriority.HIGH);
            waiting.setStatus(QueueStatus.WAITING);

            HumanQueueItem done = createQueueItem(UUID.randomUUID(), TicketPriority.URGENT);
            done.setStatus(QueueStatus.DONE);

            repository.save(waiting);
            repository.save(done);

            List<HumanQueueItem> ordered = repository.findWaitingAndClaimedOrdered();

            assertThat(ordered).hasSize(1);
            assertThat(ordered.get(0).getStatus()).isEqualTo(QueueStatus.WAITING);
        }

        @Test
        @DisplayName("should include CLAIMED items")
        void shouldIncludeClaimedItems() {
            HumanQueueItem waiting = createQueueItem(UUID.randomUUID(), TicketPriority.HIGH);
            waiting.setStatus(QueueStatus.WAITING);

            HumanQueueItem claimed = createQueueItem(UUID.randomUUID(), TicketPriority.MEDIUM);
            claimed.setStatus(QueueStatus.CLAIMED);

            repository.save(waiting);
            repository.save(claimed);

            List<HumanQueueItem> ordered = repository.findWaitingAndClaimedOrdered();

            assertThat(ordered).hasSize(2);
            assertThat(ordered.get(0).getStatus()).isEqualTo(QueueStatus.WAITING);
            assertThat(ordered.get(1).getStatus()).isEqualTo(QueueStatus.CLAIMED);
        }
    }
}