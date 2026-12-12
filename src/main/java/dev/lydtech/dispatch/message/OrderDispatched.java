package dev.lydtech.dispatch.message;

import lombok.Builder;

import java.util.UUID;

/**
 * Modified by Pierrot on 12-12-2026
 */
@Builder
public record OrderDispatched(UUID orderId) {
}
