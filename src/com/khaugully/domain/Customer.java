package com.khaugully.domain;

import com.khaugully.domain.EntityId.CustomerId;

public final class Customer extends Person<CustomerId> {
    public Customer(CustomerId id, String name, Location location) { super(id, name, location); }
    @Override public String role() { return "Customer"; }
}
