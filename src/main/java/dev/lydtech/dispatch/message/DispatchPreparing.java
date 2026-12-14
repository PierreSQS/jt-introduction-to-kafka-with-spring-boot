package dev.lydtech.dispatch.message;

import lombok.Builder;

import java.util.UUID;

/**
 * Modified by Pierrot on 14-12-2026
 */
@Builder
public record DispatchPreparing(UUID orderId) {
}
