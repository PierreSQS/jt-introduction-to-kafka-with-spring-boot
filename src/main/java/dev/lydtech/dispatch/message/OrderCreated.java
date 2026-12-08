package dev.lydtech.dispatch.message;

import lombok.Builder;

import java.util.UUID;

/**
 * Modified by Pierrot on 08-12-2026
 */
@Builder
public record OrderCreated(UUID orderId, String item) {
}
