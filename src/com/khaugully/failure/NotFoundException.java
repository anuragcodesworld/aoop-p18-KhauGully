package com.khaugully.failure;

public final class NotFoundException extends FoodDeliveryException {
    private static final long serialVersionUID = 1L;

    public NotFoundException(String kind, String id) {
        super("%s '%s' was not found".formatted(kind, id));
    }
}
