package com.koenig.customer_support_platform.exception;

import java.util.UUID;

public class DuplicateQueueItemException extends RuntimeException {
    public DuplicateQueueItemException(String message) {
        super(message);
    }

    public DuplicateQueueItemException(UUID ticketId) {
        super("Ticket already has an active queue entry (WAITING or CLAIMED): " + ticketId);
    }
}