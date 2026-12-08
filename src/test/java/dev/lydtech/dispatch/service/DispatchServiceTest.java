package dev.lydtech.dispatch.service;

import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.util.TestEventData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Modified by Pierrot on 08-12-2026
 */
class DispatchServiceTest {

	private DispatchService service;

	@BeforeEach
	void setUp() {
		service = new DispatchService();
	}

	@Disabled("not implemented at Chap27")
	@Test
	void process() {
		OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();
		service.process(orderCreated);
	}
}
