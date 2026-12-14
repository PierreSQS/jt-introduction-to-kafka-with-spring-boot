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
 * Modified by Pierrot on 14-12-2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchService {

	public static final String ORDER_DISPATCHED_TOPIC = "order.dispatched";
	public static final String DISPATCH_TRACKING_TOPIC = "dispatch.tracking";

	private final KafkaTemplate<String, Object> kafkaProducer;


	public void process(OrderCreated orderCreated) throws Exception {
		// get the orderId from the OrderCreated event.
		UUID orderID = orderCreated.orderId();

		// create a new DispatchPreparing event from the OrderCreated event.
		DispatchPreparing dispatchPreparing = DispatchPreparing.builder()
				.orderId(orderID)
				.build();

		// and send it to the dispatch.tracking topic synchronously using the KafkaTemplate.
		kafkaProducer.send(DISPATCH_TRACKING_TOPIC, dispatchPreparing).get();
		log.info("Sent DispatchPreparing: payload: {}", dispatchPreparing);

		// create a new OrderDispatched event from the OrderCreated event.
		OrderDispatched orderDispatched = OrderDispatched.builder()
				.orderId(orderID)
				.build();

		// and send it to the order.dispatched topic synchronously using the KafkaTemplate.
		kafkaProducer.send(ORDER_DISPATCHED_TOPIC, orderDispatched).get();
		log.info("Sent OrderDispatched: payload: {}", orderDispatched);


	}
}
