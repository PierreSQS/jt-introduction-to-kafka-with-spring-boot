package dev.lydtech.dispatch.service;

import dev.lydtech.dispatch.message.DispatchPreparing;
import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.message.OrderDispatched;
import dev.lydtech.dispatch.util.TestEventData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Modified by Pierrot on 26-12-2026
 */
class DispatchServiceTest {

	private static final String DISPATCH_TRACKING_TOPIC_ERROR_MSG = "Kafka producer error for DispatchTracking topic";
	private static final String ORDER_DISPATCHED_TOPIC_ERROR_MSG = "Kafka producer error for OrderDispatched topic";
	private KafkaTemplate<String, Object> producerMock;
	private DispatchService service;

	@BeforeEach
	void setUp() {
		producerMock = mock(KafkaTemplate.class);
		service = new DispatchService(producerMock);
	}

	@Test
	void process_Success() throws Exception {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();

		// Mock the KafkaTemplate's send method to return a completed future when sending to the DispatchTracking topic.
		given(producerMock.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class)))
				.willReturn(mock(CompletableFuture.class));

		// Mock the KafkaTemplate's send method to return a completed future when sending to the OrderDispatched topic.
		given(producerMock.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class)))
				.willReturn(mock(CompletableFuture.class));

		service.process(orderCreated);

		// Verify that the KafkaTemplate's send method was called with the correct topic and event type, once.
		verify(producerMock, times(1))
				.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class));

		// Verify that the KafkaTemplate's send method was called with the correct topic and event type, once.
		verify(producerMock, times(1))
				.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class));

	}

	@Test
	void process_DispatchTrackingProducerThrowsException() {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();

		given(producerMock.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class)))
				.willThrow(new RuntimeException(DISPATCH_TRACKING_TOPIC_ERROR_MSG));

		assertThatThrownBy(() -> service.process(orderCreated))
				.isInstanceOf(RuntimeException.class)
				.hasMessage(DISPATCH_TRACKING_TOPIC_ERROR_MSG);

		// Verify that the KafkaTemplate's send method was called with the topic 'dispatch.tracking'
		// and event type DispatchPreparing, once.
		verify(producerMock, times(1))
				.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class));

		// Verify that the KafkaTemplate's send method was never called with the topic 'order.dispatched'
		// and event type OrderDispatched.
		verify(producerMock, never())
				.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class));

	}

	@Test
	void process_OrderDispatchedProducerThrowsException() {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();

		given(producerMock.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class)))
				.willReturn(mock(CompletableFuture.class));

		given(producerMock.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class)))
				.willThrow(new RuntimeException(ORDER_DISPATCHED_TOPIC_ERROR_MSG));

		assertThatThrownBy(() -> service.process(orderCreated))
				.isInstanceOf(RuntimeException.class)
				.hasMessage(ORDER_DISPATCHED_TOPIC_ERROR_MSG);

		// verify that the KafkaTemplate's send method was called with the topic 'dispatch.tracking'
		// and event type DispatchPreparing, once.
		verify(producerMock, times(1))
				.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class));

		// Verify that the KafkaTemplate's send method was called with the topic 'order.dispatched'
		// and event type OrderDispatched, once.
		verify(producerMock, times(1))
				.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class));

	}

	@Test
	void process_OrderDispatchedSendFutureFails() {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();
		RuntimeException sendFailure = new RuntimeException("Kafka send failed when sending to 'order.dispatched' topic");

		// send() to DISPATCH_TRACKING_TOPIC succeeds: get() on the mocked future returns null, without any exception.
		given(producerMock.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class)))
				.willReturn(mock(CompletableFuture.class));

		// send() to ORDER_DISPATCHED_TOPIC returns normally.
		// The failed future makes get() throw an ExecutionException.
		given(producerMock.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class)))
				.willReturn(CompletableFuture.failedFuture(sendFailure));

		assertThatThrownBy(() -> service.process(orderCreated))
				.isInstanceOf(ExecutionException.class)
				.hasMessage(sendFailure.toString())
				.hasCause(sendFailure);
	}

	@Test
	void process_DispatchTrackingSendFutureFails() {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();
		RuntimeException sendFailure = new RuntimeException("Kafka send failed when sending to 'dispatch.tracking' topic");

		// send() to DISPATCH_TRACKING_TOPIC succeeds, but the delivery fails.
		// get() throws an ExecutionException.
		given(producerMock.send(eq(DispatchService.DISPATCH_TRACKING_TOPIC), any(DispatchPreparing.class)))
				.willReturn(CompletableFuture.failedFuture(sendFailure));

		assertThatThrownBy(() -> service.process(orderCreated))
				.isInstanceOf(ExecutionException.class)
				.hasMessage(sendFailure.toString())
				.hasCause(sendFailure);

		// Verify that process() breaks and does not attempt to send the OrderDispatched event
		// when the DispatchPreparing send fails.
		verify(producerMock, never())
				.send(eq(DispatchService.ORDER_DISPATCHED_TOPIC), any(OrderDispatched.class));

	}
}
