package dev.lydtech.dispatch.service;

import dev.lydtech.dispatch.message.DispatchPreparing;
import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.message.OrderDispatched;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Modified by Pierrot on 30-12-2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchService {

	public static final String ORDER_DISPATCHED_TOPIC = "order.dispatched";
	public static final String DISPATCH_TRACKING_TOPIC = "dispatch.tracking";

	private static final UUID APPLICATION_ID = UUID.randomUUID();

	private final KafkaTemplate<String, Object> kafkaProducer;


	public void process(String key, OrderCreated orderCreated) throws Exception {
		// get the orderId from the OrderCreated event.
		UUID orderId = orderCreated.orderId();

		// create a new DispatchPreparing event from the OrderCreated event.
		DispatchPreparing dispatchPreparing = DispatchPreparing.builder()
				.orderId(orderId)
				.build();

		// and send it to the dispatch.tracking topic synchronously using the KafkaTemplate.
		kafkaProducer.send(DISPATCH_TRACKING_TOPIC, key, dispatchPreparing).get();
		log.info("Sent DispatchPreparing: key: {}, payload: {}", key, dispatchPreparing);

		// create a new OrderDispatched event from the OrderCreated event.
		OrderDispatched orderDispatched = OrderDispatched.builder()
				.orderId(orderId)
				.processedById(APPLICATION_ID)
				.notes("Dispatched: " + orderCreated.item())
				.build();

		// and send it to the order.dispatched topic synchronously using the KafkaTemplate.
		kafkaProducer.send(ORDER_DISPATCHED_TOPIC, key, orderDispatched).get();
		log.info("Sent OrderDispatched: key: {}, payload: {}", key, orderDispatched);
	}
}
