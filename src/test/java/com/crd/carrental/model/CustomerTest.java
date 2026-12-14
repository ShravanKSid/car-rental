package com.crd.carrental.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CustomerTest {

    @Test
    void createsValidCustomer() {
        var customer = new Customer("C-1", "Alice Smith", "alice@example.com");
        assertEquals("Alice Smith", customer.name());
    }

    @Test
    void rejectsBlankFields() {
        assertThrows(IllegalArgumentException.class, () -> new Customer(" ", "Alice", "a@example.com"));
        assertThrows(IllegalArgumentException.class, () -> new Customer("C-1", "", "a@example.com"));
        assertThrows(IllegalArgumentException.class, () -> new Customer("C-1", "Alice", " "));
    }

    @Test
    void rejectsNullFields() {
        assertThrows(NullPointerException.class, () -> new Customer(null, "Alice", "a@example.com"));
    }

    @Test
    void rejectsInvalidEmail() {
        assertThrows(IllegalArgumentException.class, () -> new Customer("C-1", "Alice", "not-an-email"));
    }
}
