package com.koenig.customer_support_platform.dto;

import com.koenig.customer_support_platform.entity.EscalationReason;
import com.koenig.customer_support_platform.entity.TicketCategory;
import com.koenig.customer_support_platform.entity.TicketPriority;
import com.koenig.customer_support_platform.entity.QueueStatus;
import java.time.Instant;
import java.util.UUID;

public class HumanQueueResponse {
    private UUID queueId;
    private UUID ticketId;
    private TicketPriority priority;
    private TicketCategory category;
    private EscalationReason reason;
    private String subject;
    private String summary;
    private String recommendedNextAction;
    private QueueStatus status;
    private Instant enqueuedAt;
    private int position;

    public HumanQueueResponse() {}

    public HumanQueueResponse(UUID queueId, UUID ticketId, TicketPriority priority,
                              TicketCategory category, EscalationReason reason,
                              String subject, String summary, String recommendedNextAction,
                              QueueStatus status, Instant enqueuedAt, int position) {
        this.queueId = queueId;
        this.ticketId = ticketId;
        this.priority = priority;
        this.category = category;
        this.reason = reason;
        this.subject = subject;
        this.summary = summary;
        this.recommendedNextAction = recommendedNextAction;
        this.status = status;
        this.enqueuedAt = enqueuedAt;
        this.position = position;
    }

    public UUID getQueueId() {
        return queueId;
    }

    public void setQueueId(UUID queueId) {
        this.queueId = queueId;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public void setTicketId(UUID ticketId) {
        this.ticketId = ticketId;
    }

    public TicketPriority getPriority() {
        return priority;
    }

    public void setPriority(TicketPriority priority) {
        this.priority = priority;
    }

    public TicketCategory getCategory() {
        return category;
    }

    public void setCategory(TicketCategory category) {
        this.category = category;
    }

    public EscalationReason getReason() {
        return reason;
    }

    public void setReason(EscalationReason reason) {
        this.reason = reason;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getRecommendedNextAction() {
        return recommendedNextAction;
    }

    public void setRecommendedNextAction(String recommendedNextAction) {
        this.recommendedNextAction = recommendedNextAction;
    }

    public QueueStatus getStatus() {
        return status;
    }

    public void setStatus(QueueStatus status) {
        this.status = status;
    }

    public Instant getEnqueuedAt() {
        return enqueuedAt;
    }

    public void setEnqueuedAt(Instant enqueuedAt) {
        this.enqueuedAt = enqueuedAt;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(int position) {
        this.position = position;
    }
}