package com.koenig.customer_support_platform.service;

import com.koenig.customer_support_platform.dto.HumanQueueRequest;
import com.koenig.customer_support_platform.dto.HumanQueueResponse;
import com.koenig.customer_support_platform.entity.HumanQueueItem;
import com.koenig.customer_support_platform.entity.QueueStatus;
import com.koenig.customer_support_platform.exception.DuplicateQueueItemException;
import com.koenig.customer_support_platform.exception.TicketNotFoundException;
import com.koenig.customer_support_platform.repository.HumanQueueRepository;
import com.koenig.customer_support_platform.repository.TicketRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class HumanQueueService {
    private final HumanQueueRepository queueRepository;
    private final TicketRepository ticketRepository;

    public HumanQueueService(HumanQueueRepository queueRepository, TicketRepository ticketRepository) {
        this.queueRepository = queueRepository;
        this.ticketRepository = ticketRepository;
    }

    public HumanQueueResponse enqueue(HumanQueueRequest request) {
        UUID ticketId = request.getTicketId();

        // Verify ticket exists
        if (!ticketRepository.existsById(ticketId)) {
            throw new TicketNotFoundException(ticketId);
        }

        // Reject duplicate active entry for same ticket - use synchronized block to prevent race conditions
        synchronized (this) {
            if (queueRepository.existsActiveByTicketId(ticketId)) {
                throw new DuplicateQueueItemException(ticketId);
            }

            // Create and save queue item
            HumanQueueItem item = new HumanQueueItem();
            item.setTicketId(ticketId);
            item.setPriority(request.getPriority());
            item.setCategory(request.getCategory());
            item.setReason(request.getReason());
            item.setSentiment(request.getSentiment());
            item.setCustomerName(request.getCustomerName());
            item.setCustomerEmail(request.getCustomerEmail());
            item.setSubject(request.getSubject());
            item.setSummary(request.getSummary());
            item.setAttemptedSteps(request.getAttemptedSteps());
            item.setSuggestedReply(request.getSuggestedReply());
            item.setRecommendedNextAction(request.getRecommendedNextAction());
            item.setSources(request.getSources());

            HumanQueueItem saved = queueRepository.save(item);

            // Calculate position in WAITING queue
            int position = calculatePosition(saved);

            return toResponse(saved, position);
        }
    }

    public List<HumanQueueResponse> list() {
        List<HumanQueueItem> items = queueRepository.findWaitingAndClaimedOrdered();
        return items.stream()
                .map(this::toResponseWithPosition)
                .toList();
    }

    private int calculatePosition(HumanQueueItem item) {
        List<HumanQueueItem> waitingItems = queueRepository.findWaitingAndClaimedOrdered()
                .stream()
                .filter(i -> i.getStatus() == QueueStatus.WAITING)
                .toList();

        for (int i = 0; i < waitingItems.size(); i++) {
            if (waitingItems.get(i).getQueueId().equals(item.getQueueId())) {
                return i + 1;
            }
        }
        return 1; // Default position if not found (shouldn't happen)
    }

    private HumanQueueResponse toResponse(HumanQueueItem item, int position) {
        return new HumanQueueResponse(
                item.getQueueId(),
                item.getTicketId(),
                item.getPriority(),
                item.getCategory(),
                item.getReason(),
                item.getSubject(),
                item.getSummary(),
                item.getRecommendedNextAction(),
                item.getStatus(),
                item.getEnqueuedAt(),
                position
        );
    }

    private HumanQueueResponse toResponseWithPosition(HumanQueueItem item) {
        int position = calculatePosition(item);
        return toResponse(item, position);
    }
}