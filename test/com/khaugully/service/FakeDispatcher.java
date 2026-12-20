package com.khaugully.service;

import com.khaugully.dispatch.Dispatcher;
import com.khaugully.domain.DeliveryPartner;
import com.khaugully.domain.Order;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.function.Supplier;

/** Test double: lowest-id available partner, FIFO queue. Lets Anup test OrderService without Jaivardhan's code. */
final class FakeDispatcher implements Dispatcher {
    private final Supplier<Collection<DeliveryPartner>> partners;
    private final Queue<Order> waiting = new ArrayDeque<>();

    FakeDispatcher(Supplier<Collection<DeliveryPartner>> partners) { this.partners = partners; }

    @Override public synchronized List<Assignment> submit(Order o) { waiting.add(o); return drain(); }

    @Override public synchronized List<Assignment> drain() {
        List<Assignment> made = new ArrayList<>();
        while (!waiting.isEmpty()) {
            Order head = waiting.peek();
            if (head.status().isTerminal()) { waiting.poll(); continue; }
            Optional<DeliveryPartner> p = partners.get().stream()
                    .filter(DeliveryPartner::isAvailable).min(Comparator.comparing(x -> x.id().value()));
            if (p.isEmpty() || !p.get().tryReserve()) break;
            head.assignPartner(p.get());
            waiting.poll();
            made.add(new Assignment(head, p.get()));
        }
        return made;
    }

    @Override public synchronized int waitingCount() { return waiting.size(); }
}
