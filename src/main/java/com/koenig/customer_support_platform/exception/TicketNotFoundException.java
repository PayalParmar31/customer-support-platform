package com.koenig.customer_support_platform.exception;

import java.util.UUID;

public class TicketNotFoundException extends RuntimeException {
    public TicketNotFoundException(String message) {
        super(message);
    }

    public TicketNotFoundException(UUID id) {
        super("Ticket not found with id: " + id);
    }
}