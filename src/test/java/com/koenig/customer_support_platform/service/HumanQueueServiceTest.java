package com.koenig.customer_support_platform.service;

import com.koenig.customer_support_platform.dto.HumanQueueRequest;
import com.koenig.customer_support_platform.dto.HumanQueueResponse;
import com.koenig.customer_support_platform.entity.EscalationReason;
import com.koenig.customer_support_platform.entity.HumanQueueItem;
import com.koenig.customer_support_platform.entity.QueueStatus;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.exception.DuplicateQueueItemException;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.repository.HumanQueueRepository;
import com.koenig.customer_support_platform.repository.TicketRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@org.junit.jupiter.api.extension.ExtendWith(MockitoExtension.class)
@DisplayName("HumanQueueService")
class HumanQueueServiceTest {

    @Mock
    private HumanQueueRepository queueRepository;

    @Mock
    private TicketRepository ticketRepository;

    private HumanQueueService queueService;

    @BeforeEach
    void setUp() {
        queueService = new HumanQueueService(queueRepository, ticketRepository);
    }

    private HumanQueueRequest createValidRequest(UUID ticketId) {
        HumanQueueRequest request = new HumanQueueRequest();
        request.setTicketId(ticketId);
        request.setPriority(TicketPriority.URGENT);
        request.setCategory(TicketCategory.TECHNICAL);
        request.setReason(EscalationReason.URGENT_PRIORITY);
        request.setSentiment("frustrated");
        request.setCustomerName("John Doe");
        request.setCustomerEmail("john@example.com");
        request.setSubject("Test subject");
        request.setSummary("Test summary");
        request.setAttemptedSteps(List.of("Step 1", "Step 2"));
        request.setSuggestedReply("Suggested reply");
        request.setRecommendedNextAction("Escalate to human");
        request.setSources(List.of("source1", "source2"));
        return request;
    }

    private HumanQueueItem createQueueItem(UUID queueId, UUID ticketId, TicketPriority priority) {
        HumanQueueItem item = new HumanQueueItem();
        item.setQueueId(queueId);
        item.setTicketId(ticketId);
        item.setPriority(priority);
        item.setCategory(TicketCategory.TECHNICAL);
        item.setReason(EscalationReason.URGENT_PRIORITY);
        item.setSentiment("frustrated");
        item.setCustomerName("John Doe");
        item.setCustomerEmail("john@example.com");
        item.setSubject("Test subject");
        item.setSummary("Test summary");
        item.setAttemptedSteps(List.of("Step 1", "Step 2"));
        item.setSuggestedReply("Suggested reply");
        item.setRecommendedNextAction("Escalate to human");
        item.setSources(List.of("source1", "source2"));
        item.setStatus(QueueStatus.WAITING);
        item.setEnqueuedAt(Instant.now());
        return item;
    }

    @Nested
    @DisplayName("enqueue()")
    class EnqueueTests {

        @Test
        @DisplayName("should store the item and return position 1 for the first item")
        void shouldStoreItemAndReturnPosition1ForFirstItem() {
            // Arrange
            UUID ticketId = UUID.randomUUID();
            UUID queueId = UUID.randomUUID();
            HumanQueueRequest request = createValidRequest(ticketId);

            when(ticketRepository.existsById(ticketId)).thenReturn(true);
            when(queueRepository.existsActiveByTicketId(ticketId)).thenReturn(false);
            when(queueRepository.save(any(HumanQueueItem.class))).thenAnswer(inv -> {
                HumanQueueItem saved = inv.getArgument(0);
                saved.setQueueId(queueId);
                return saved;
            });
            when(queueRepository.findWaitingAndClaimedOrdered()).thenReturn(List.of());

            // Act
            HumanQueueResponse response = queueService.enqueue(request);

            // Assert
            assertThat(response.getQueueId()).isEqualTo(queueId);
            assertThat(response.getTicketId()).isEqualTo(ticketId);
            assertThat(response.getPriority()).isEqualTo(TicketPriority.URGENT);
            assertThat(response.getStatus()).isEqualTo(QueueStatus.WAITING);
            assertThat(response.getPosition()).isEqualTo(1);
            assertThat(response.getEnqueuedAt()).isNotNull();
            verify(queueRepository).save(any(HumanQueueItem.class));
        }

        @Test
        @DisplayName("should throw TicketNotFoundException for an unknown ticket")
        void shouldThrowTicketNotFoundExceptionForUnknownTicket() {
            // Arrange
            UUID unknownTicketId = UUID.randomUUID();
            HumanQueueRequest request = createValidRequest(unknownTicketId);

            when(ticketRepository.existsById(unknownTicketId)).thenReturn(false);

            // Act & Assert
            assertThatThrownBy(() -> queueService.enqueue(request))
                    .isInstanceOf(TicketNotFoundException.class)
                    .hasMessageContaining(unknownTicketId.toString());

            verify(queueRepository, never()).save(any());
        }

        @Test
        @DisplayName("should throw DuplicateQueueItemException for a ticket already WAITING")
        void shouldThrowDuplicateQueueItemExceptionForTicketAlreadyWaiting() {
            // Arrange
            UUID ticketId = UUID.randomUUID();
            HumanQueueRequest request = createValidRequest(ticketId);

            when(ticketRepository.existsById(ticketId)).thenReturn(true);
            when(queueRepository.existsActiveByTicketId(ticketId)).thenReturn(true);

            // Act & Assert
            assertThatThrownBy(() -> queueService.enqueue(request))
                    .isInstanceOf(DuplicateQueueItemException.class)
                    .hasMessageContaining(ticketId.toString());

            verify(queueRepository, never()).save(any());
        }

        @Test
        @DisplayName("should allow the same ticket again if the earlier entry is DONE")
        void shouldAllowSameTicketAgainIfEarlierEntryIsDone() {
            // Arrange
            UUID ticketId = UUID.randomUUID();
            UUID queueId = UUID.randomUUID();
            HumanQueueRequest request = createValidRequest(ticketId);

            when(ticketRepository.existsById(ticketId)).thenReturn(true);
            when(queueRepository.existsActiveByTicketId(ticketId)).thenReturn(false); // No ACTIVE entry
            when(queueRepository.save(any(HumanQueueItem.class))).thenAnswer(inv -> {
                HumanQueueItem saved = inv.getArgument(0);
                saved.setQueueId(queueId);
                return saved;
            });
            when(queueRepository.findWaitingAndClaimedOrdered()).thenReturn(List.of());

            // Act
            HumanQueueResponse response = queueService.enqueue(request);

            // Assert
            assertThat(response.getQueueId()).isEqualTo(queueId);
            assertThat(response.getTicketId()).isEqualTo(ticketId);
            verify(queueRepository).save(any(HumanQueueItem.class));
        }
    }

    @Nested
    @DisplayName("list()")
    class ListTests {

        @Test
        @DisplayName("should order URGENT first, then by oldest enqueuedAt")
        void shouldOrderUrgentFirstThenByOldestEnqueuedAt() {
            // Arrange
            Instant now = Instant.now();
            UUID queueId1 = UUID.randomUUID();
            UUID queueId2 = UUID.randomUUID();
            UUID ticketId1 = UUID.randomUUID();
            UUID ticketId2 = UUID.randomUUID();

            HumanQueueItem urgentItem = createQueueItem(queueId1, ticketId1, TicketPriority.URGENT);
            urgentItem.setEnqueuedAt(now.plusSeconds(100)); // newer

            HumanQueueItem highItem = createQueueItem(queueId2, ticketId2, TicketPriority.HIGH);
            highItem.setEnqueuedAt(now); // older

            when(queueRepository.findWaitingAndClaimedOrdered()).thenReturn(List.of(urgentItem, highItem));

            // Act
            List<HumanQueueResponse> responses = queueService.list();

            // Assert
            assertThat(responses).hasSize(2);
            assertThat(responses.get(0).getPriority()).isEqualTo(TicketPriority.URGENT);
            assertThat(responses.get(1).getPriority()).isEqualTo(TicketPriority.HIGH);
            assertThat(responses.get(0).getPosition()).isEqualTo(1);
            assertThat(responses.get(1).getPosition()).isEqualTo(2);
        }

        @Test
        @DisplayName("should exclude DONE items")
        void shouldExcludeDoneItems() {
            // Arrange
            UUID queueId1 = UUID.randomUUID();
            UUID queueId2 = UUID.randomUUID();
            UUID ticketId1 = UUID.randomUUID();
            UUID ticketId2 = UUID.randomUUID();

            HumanQueueItem waitingItem = createQueueItem(queueId1, ticketId1, TicketPriority.URGENT);
            waitingItem.setStatus(QueueStatus.WAITING);

            HumanQueueItem doneItem = createQueueItem(queueId2, ticketId2, TicketPriority.HIGH);
            doneItem.setStatus(QueueStatus.DONE);

            when(queueRepository.findWaitingAndClaimedOrdered()).thenReturn(List.of(waitingItem));

            // Act
            List<HumanQueueResponse> responses = queueService.list();

            // Assert
            assertThat(responses).hasSize(1);
            assertThat(responses.get(0).getStatus()).isEqualTo(QueueStatus.WAITING);
        }

        @Test
        @DisplayName("should include CLAIMED items")
        void shouldIncludeClaimedItems() {
            // Arrange
            UUID queueId1 = UUID.randomUUID();
            UUID queueId2 = UUID.randomUUID();
            UUID ticketId1 = UUID.randomUUID();
            UUID ticketId2 = UUID.randomUUID();

            HumanQueueItem waitingItem = createQueueItem(queueId1, ticketId1, TicketPriority.URGENT);
            waitingItem.setStatus(QueueStatus.WAITING);

            HumanQueueItem claimedItem = createQueueItem(queueId2, ticketId2, TicketPriority.HIGH);
            claimedItem.setStatus(QueueStatus.CLAIMED);

            when(queueRepository.findWaitingAndClaimedOrdered()).thenReturn(List.of(waitingItem, claimedItem));

            // Act
            List<HumanQueueResponse> responses = queueService.list();

            // Assert
            assertThat(responses).hasSize(2);
            assertThat(responses.get(0).getStatus()).isEqualTo(QueueStatus.WAITING);
            assertThat(responses.get(1).getStatus()).isEqualTo(QueueStatus.CLAIMED);
        }
    }
}