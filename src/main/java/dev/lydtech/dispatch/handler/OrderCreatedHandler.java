package dev.lydtech.dispatch.handler;

import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.service.DispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Modified by Pierrot on 12-12-2026
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class OrderCreatedHandler {

	private final DispatchService dispatchService;

	// Use the listener container factory declared in DispatchConfiguration.
	@KafkaListener(
			id = "orderConsumerClient",
			topics = "order.created",
			groupId = "dispatch.order.created.consumer",
			containerFactory = "kafkaListenerContainerFactory"
	)
	public void listen(OrderCreated orderCreated) {
		log.info("Received message: payload: {}", orderCreated);
		try {
			dispatchService.process(orderCreated);
		} catch (Exception e) {
			log.error("Processing failed for order: {}", orderCreated, e);
		}
	}
}
