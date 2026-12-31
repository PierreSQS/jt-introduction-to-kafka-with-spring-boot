package dev.lydtech.dispatch.handler;

import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.service.DispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Modified by Pierrot on 30-12-2026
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
	public void listen(@Header(KafkaHeaders.RECEIVED_PARTITION) Integer partition,
					   @Header(KafkaHeaders.RECEIVED_KEY) String key,
					   @Payload OrderCreated orderCreated) {
		log.info("Received message: partition: {}, key: {}, payload: {}", partition, key, orderCreated);
		try {
			dispatchService.process(key, orderCreated);
		} catch (Exception e) {
			log.error("Processing failed for order: {}", orderCreated, e);
		}
	}
}
