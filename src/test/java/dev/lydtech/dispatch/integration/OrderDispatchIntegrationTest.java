package dev.lydtech.dispatch.integration;

import dev.lydtech.dispatch.message.DispatchPreparing;
import dev.lydtech.dispatch.message.OrderCreated;
import dev.lydtech.dispatch.message.OrderDispatched;
import dev.lydtech.dispatch.util.TestEventData;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Modified by Pierrot on 31-12-2026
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

    @Autowired
    KafkaTemplate<String, Object> kafkaTemplate;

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

        // Message keys received during the test, so that the test method can compare them with the key it sent
        AtomicReference<String> orderDispatchedKeyRef = new AtomicReference<>();
        AtomicReference<String> dispatchTrackingKeyRef = new AtomicReference<>();

        // Add your @KafkaListener methods here for testing
        @KafkaListener(groupId = "KafkaIntegrationTest", topics = ORDER_DISPATCHED_TOPIC)
        void onReceiveOrderDispatched(@Header(KafkaHeaders.RECEIVED_KEY) String key,
                                      @Payload OrderDispatched orderDispatched) {
            log.info("Received msg key: {} - OrderDispatched event: {}", key, orderDispatched);

            // assert that event and its key have been received correctly,
            // thus sent on the topic 'order.dispatched' by the DispatchService
            assertThat(orderDispatched).isNotNull();
            assertThat(key).isNotNull();

            orderDispatchedKeyRef.set(key);
            orderDispatchedCounter.incrementAndGet();
        }

        @KafkaListener(groupId = "KafkaIntegrationTest", topics = DISPATCH_TRACKING_TOPIC)
        void onReceiveDispatchTracking(@Header(KafkaHeaders.RECEIVED_KEY) String key,
                                       @Payload DispatchPreparing dispatchPreparing) {
            log.info("Received msg key: {} - DispatchTracking event: {}", key, dispatchPreparing);

            // assert that event and its key have been received correctly,
            // thus sent on the topic 'dispatch.tracking' by the DispatchService
            assertThat(dispatchPreparing).isNotNull();
            assertThat(key).isNotNull();

            dispatchTrackingKeyRef.set(key);
            dispatchPreparingCounter.incrementAndGet();
        }

    }


    @Test
    void testOrderDispatchFlow() throws  Exception {
        log.info("Running Order Dispatch Integration Test");

        OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();
        String key = "order-key-456";

        send(ORDER_CREATED_TOPIC, key, orderCreated);

        await().atMost(3, TimeUnit.SECONDS).pollDelay(100, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> assertThat(testListeners.dispatchPreparingCounter.get()).isEqualTo(1));
        await().atMost(1, TimeUnit.SECONDS).pollDelay(100, TimeUnit.MILLISECONDS)
                .untilAsserted(() -> assertThat(testListeners.orderDispatchedCounter.get()).isEqualTo(1));

        assertThat(testListeners.dispatchTrackingKeyRef.get()).isEqualTo(key);
        assertThat(testListeners.orderDispatchedKeyRef.get()).isEqualTo(key);

    }

    // send synchronously: .get() waits until the broker has the message
    private void send(String topic, String key, Object data) throws Exception {
        kafkaTemplate.send(MessageBuilder
                .withPayload(data)
                .setHeader(KafkaHeaders.TOPIC, topic)
                .setHeader(KafkaHeaders.KEY, key)
                .build()).get();
    }
}
