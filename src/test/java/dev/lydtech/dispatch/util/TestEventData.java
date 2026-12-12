package dev.lydtech.dispatch.util;

import dev.lydtech.dispatch.message.OrderCreated;

import java.util.UUID;

/**
 * Modified by Pierrot on 12-12-2026
 */
public class TestEventData {
    // Builds a sample OrderCreated event for testing purposes.
    public static OrderCreated buildOrderCreatedEvent() {
        return OrderCreated.builder()
                .orderId(UUID.randomUUID())
                .item("Test Item")
                .build();
    }
}
