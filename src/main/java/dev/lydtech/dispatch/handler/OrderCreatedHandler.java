package dev.lydtech.dispatch.handler;

import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.service.DispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Modified by Pierrot on 08-12-2026
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class OrderCreatedHandler {

	private final DispatchService dispatchService;

	@KafkaListener(
			id = "orderConsumerClient",
			topics = "order.created",
			groupId = "dispatch.order.created.consumer"
	)
	public void listen(OrderCreated orderCreated) {
		log.info("Received message: payload: {}", orderCreated);
		dispatchService.process(orderCreated);
	}
}
