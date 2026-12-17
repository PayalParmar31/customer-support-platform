package com.koenig.customer_support_platform.repository;

import com.koenig.customer_support_platform.entity.HumanQueueItem;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Repository
public class HumanQueueRepository {
    private final Map<UUID, HumanQueueItem> store = new ConcurrentHashMap<>();

    public Collection<HumanQueueItem> findAll() {
        return store.values();
    }

    public Optional<HumanQueueItem> findById(UUID queueId) {
        return Optional.ofNullable(store.get(queueId));
    }

    public Optional<HumanQueueItem> findByTicketId(UUID ticketId) {
        return store.values().stream()
                .filter(item -> item.getTicketId().equals(ticketId))
                .findFirst();
    }

    public HumanQueueItem save(HumanQueueItem item) {
        store.put(item.getQueueId(), item);
        return item;
    }

    public void deleteById(UUID queueId) {
        store.remove(queueId);
    }

    public boolean existsActiveByTicketId(UUID ticketId) {
        return store.values().stream()
                .anyMatch(item -> item.getTicketId().equals(ticketId)
                        && (item.getStatus() == com.koenig.customer_support_platform.entity.QueueStatus.WAITING
                        || item.getStatus() == com.koenig.customer_support_platform.entity.QueueStatus.CLAIMED));
    }

    public List<HumanQueueItem> findWaitingAndClaimedOrdered() {
        return store.values().stream()
                .filter(item -> item.getStatus() == com.koenig.customer_support_platform.entity.QueueStatus.WAITING
                        || item.getStatus() == com.koenig.customer_support_platform.entity.QueueStatus.CLAIMED)
                .sorted((a, b) -> {
                    int priorityOrder = Integer.compare(b.getPriority().ordinal(), a.getPriority().ordinal());
                    if (priorityOrder != 0) {
                        return priorityOrder;
                    }
                    return a.getEnqueuedAt().compareTo(b.getEnqueuedAt());
                })
                .collect(Collectors.toList());
    }
}