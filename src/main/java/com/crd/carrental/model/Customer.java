package com.crd.carrental.model;

import java.util.Objects;

/** Minimal customer details captured when making a reservation. */
public record Customer(String id, String name, String email) {

    public Customer {
        requireNotBlank(id, "id");
        requireNotBlank(name, "name");
        requireNotBlank(email, "email");
        if (!email.contains("@")) {
            throw new IllegalArgumentException("email is not valid: " + email);
        }
    }

    private static void requireNotBlank(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
