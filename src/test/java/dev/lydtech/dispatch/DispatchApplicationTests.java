package dev.lydtech.dispatch;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Modified by Pierrot on 08-12-2026
 */
@SpringBootTest
class DispatchApplicationTests {

	@Test
	void contextLoads(ApplicationContext appCtx) {
		// Verify that the application context loads successfully
		assertThat(appCtx).isNotNull();
	}

}
