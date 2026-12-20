package com.khaugully.dispatch;

import com.khaugully.domain.DeliveryPartner;
import com.khaugully.domain.Order;
import java.util.List;

/**
 * SEAM between the service layer (Anup) and the dispatch engine (Jaivardhan).
 * OrderService depends on this interface only, so it compiles and is tested without any real dispatcher.
 *
 * <p>CONTRACT. Implementations guarantee:
 * <ol>
 *   <li>Every returned Assignment means the partner was reserved (BUSY) and {@code order.assignPartner} was called.</li>
 *   <li>A partner is never assigned to two live orders; an order is never assigned twice.</li>
 *   <li>Orders that cannot be served yet wait in first-come-first-served order (back-pressure, never rejection).</li>
 *   <li>Orders that became terminal (cancelled) while waiting are dropped.</li>
 *   <li>All methods are safe to call from several threads.</li>
 * </ol>
 */
public interface Dispatcher {

    record Assignment(Order order, DeliveryPartner partner) {}

    /** Queue the order, then serve the queue. Returns every assignment made by this call. */
    List<Assignment> submit(Order order);

    /** Serve the queue again; call when a partner may have become free. */
    List<Assignment> drain();

    int waitingCount();
}
