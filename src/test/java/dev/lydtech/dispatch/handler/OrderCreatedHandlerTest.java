package dev.lydtech.dispatch.handler;

import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.service.DispatchService;
import dev.lydtech.dispatch.util.TestEventData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Modified by Pierrot on 30-12-2026
 */
class OrderCreatedHandlerTest {

	private OrderCreatedHandler handler;
	private DispatchService dispatchServiceMock;

	@BeforeEach
	void setUp() {
		dispatchServiceMock = mock(DispatchService.class);
		handler = new OrderCreatedHandler(dispatchServiceMock);
	}

	@Test
	void listen_Success() throws Exception {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();

		// listen() must pass the received key on to process(), unchanged.
		// Unlike the course (random key, partition 0), the key is the orderId, as in production,
		// and the partition is 1: listen() only logs it, so any value works.
		String key = orderCreated.orderId().toString();
		handler.listen(1,key, orderCreated);

		verify(dispatchServiceMock, times(1)).process(key,orderCreated);
	}

	@Test
	void listen_ServiceThrowsException() throws Exception {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();
		String key = orderCreated.orderId().toString();

		doThrow(new RuntimeException("Service error"))
				.when(dispatchServiceMock).process(key, orderCreated);

		handler.listen(1,key, orderCreated);

		verify(dispatchServiceMock, times(1)).process(key, orderCreated);
	}
}
