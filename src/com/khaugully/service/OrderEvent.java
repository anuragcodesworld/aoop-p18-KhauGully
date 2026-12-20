package com.khaugully.service;

import com.khaugully.domain.EntityId.OrderId;
import java.time.Instant;

/** Immutable event published to listeners. */
public record OrderEvent(OrderId orderId, String message, Instant at) {}
