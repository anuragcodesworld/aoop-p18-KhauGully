package com.khaugully.domain;

import com.khaugully.failure.InvalidInputException;
import com.khaugully.util.Validate;

/** Invariant: non-blank name, strictly positive price. */
public record MenuItem(String name, Money price) {
    public MenuItem {
        name = Validate.notBlank(name, "Item name");
        if (price == null || price.paise() == 0)
            throw new InvalidInputException("Price of '" + name + "' must be greater than zero");
    }
}
