package dev.lydtech.dispatch.integration;

import dev.lydtech.dispatch.message.DispatchPreparing;
import dev.lydtech.dispatch.message.OrderDispatched;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Modified by Pierrot on 20-12-2026
 */
@Slf4j
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("test")
@EmbeddedKafka(controlledShutdown = true)
class OrderDispatchIntegrationTest {

    private static final String ORDER_CREATED_TOPIC = "order.created";
    private static final String ORDER_DISPATCHED_TOPIC = "order.dispatched";
    private static final String DISPATCH_TRACKING_TOPIC = "dispatch.tracking";

    @Autowired
    KafkaTestListeners testListeners;

    @Autowired
    EmbeddedKafkaBroker embeddedKafkaBroker;

    @Autowired
    KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

    @BeforeEach
    void setUp() {
        testListeners.dispatchPreparingCounter.set(0);
        testListeners.orderDispatchedCounter.set(0);

        // wait until every listener has its partitions, otherwise the first messages can be missed
        kafkaListenerEndpointRegistry.getListenerContainers().forEach(container ->
                ContainerTestUtils.waitForAssignment(container, embeddedKafkaBroker.getPartitionsPerTopic()));
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        KafkaTestListeners kafkaTestListeners() {
            return new KafkaTestListeners();
        }
    }

    // the listeners class
    public static class KafkaTestListeners {

        // Event counters to track the number of events received during the test
        AtomicInteger dispatchPreparingCounter = new AtomicInteger();

        AtomicInteger orderDispatchedCounter = new AtomicInteger();

        // Add your @KafkaListener methods here for testing
        @KafkaListener(groupId = "KafkaIntegrationTest", topics = ORDER_DISPATCHED_TOPIC)
        void onReceiveOrderDispatched(OrderDispatched orderDispatched) {
            log.info("Received OrderDispatched event: {}", orderDispatched);
            orderDispatchedCounter.incrementAndGet();
        }

        @KafkaListener(groupId = "KafkaIntegrationTest", topics = DISPATCH_TRACKING_TOPIC)
        void onReceiveDispatchTracking(DispatchPreparing dispatchPreparing) {
            log.info("Received DispatchTracking event: {}", dispatchPreparing);
            dispatchPreparingCounter.incrementAndGet();
        }

    }


    @Test
    void testOrderDispatchFlow() throws  Exception {
        log.info("Running Order Dispatch Integration Test");
        // Add your integration test logic here
    }
}
