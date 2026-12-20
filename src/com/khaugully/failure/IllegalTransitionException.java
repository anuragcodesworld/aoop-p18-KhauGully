package com.khaugully.failure;

public final class IllegalTransitionException extends FoodDeliveryException {
    private static final long serialVersionUID = 1L;

    public IllegalTransitionException(String message) { super(message); }
}
