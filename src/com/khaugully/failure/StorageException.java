package com.khaugully.failure;

public final class StorageException extends FoodDeliveryException {
    private static final long serialVersionUID = 1L;

    public StorageException(String message, Throwable cause) { super(message, cause); }
}
