package dev.lydtech.dispatch.service;

import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.message.OrderDispatched;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Modified by Pierrot on 12-12-2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchService {

	public static final String ORDER_DISPATCHED_TOPIC = "order.dispatched";
	private final KafkaTemplate<String, Object> kafkaProducer;


	public void process(OrderCreated orderCreated) throws Exception {
		// create a new OrderDispatched event from the OrderCreated event.
		OrderDispatched orderDispatched = OrderDispatched.builder()
				.orderId(orderCreated.orderId())
				.build();

		// and send it to the order.dispatched topic synchronously using the KafkaTemplate.
		kafkaProducer.send(ORDER_DISPATCHED_TOPIC, orderDispatched).get();
		log.info("Sent message: payload: {}", orderDispatched);
	}
}
