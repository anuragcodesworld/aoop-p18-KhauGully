package com.khaugully.dispatch;

import com.khaugully.domain.DeliveryPartner;
import com.khaugully.domain.Location;
import java.util.Collection;
import java.util.Optional;

/**
 * CONTRACT (written before any implementation; judged by PartnerSelectorContract).
 *
 * <p><b>Precondition (caller):</b> {@code partners} and {@code pickup} are non-null.
 * <p><b>Postcondition (implementer):</b>
 * <ol>
 *   <li>If a partner is returned, it is an element of {@code partners} and is AVAILABLE at the moment of the call.</li>
 *   <li>If no element of {@code partners} is available, the result is empty.</li>
 *   <li>If at least one element is available, the result is NOT empty.</li>
 *   <li>The method never reserves, moves or otherwise mutates a partner, and never mutates the collection.</li>
 * </ol>
 * <p>Availability may change after the call returns (another thread), so the caller must still use
 * {@link DeliveryPartner#tryReserve()} - selecting is a hint, reserving is the decision.
 */
public interface PartnerSelector {
    Optional<DeliveryPartner> select(Collection<DeliveryPartner> partners, Location pickup);
}
