package dev.lydtech.dispatch.util;

import dev.lydtech.dispatch.message.OrderCreated;

import java.util.UUID;

/**
 * Modified by Pierrot on 08-12-2026
 */
public class TestEventData {

    public static OrderCreated buildOrderCreatedEvent() {
        return OrderCreated.builder()
                .orderId(UUID.randomUUID())
                .item("Test Item")
                .build();
    }
}
