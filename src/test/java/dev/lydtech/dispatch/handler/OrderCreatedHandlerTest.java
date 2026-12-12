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
 * Modified by Pierrot on 12-12-2026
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
		handler.listen(orderCreated);
		verify(dispatchServiceMock, times(1)).process(orderCreated);
	}

	@Test
	void listen_ServiceThrowsException() throws Exception {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();

		doThrow(new RuntimeException("Service error"))
				.when(dispatchServiceMock).process(orderCreated);

		handler.listen(orderCreated);

		verify(dispatchServiceMock, times(1)).process(orderCreated);
	}
}
