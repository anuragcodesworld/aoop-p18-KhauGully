package com.khaugully.failure;

public final class InvalidInputException extends FoodDeliveryException {
    private static final long serialVersionUID = 1L;

    public InvalidInputException(String message) { super(message); }
}
