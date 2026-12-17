package com.koenig.customer_support_platform.repository;

import com.koenig.customer_support_platform.entity.Ticket;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class TicketRepository {
    private final Map<UUID, Ticket> store = new ConcurrentHashMap<>();

    public Collection<Ticket> findAll() {
        return store.values();
    }

    public Optional<Ticket> findById(UUID id) {
        return Optional.ofNullable(store.get(id));
    }

    public Ticket save(Ticket ticket) {
        store.put(ticket.getId(), ticket);
        return ticket;
    }

    public void deleteById(UUID id) {
        store.remove(id);
    }

    public boolean existsById(UUID id) {
        return store.containsKey(id);
    }
}