package dev.lydtech.dispatch.configuration;

import java.util.Map;

import dev.lydtech.dispatch.message.OrderCreated;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

/**
 * Modified by Pierrot on 25-12-2026
 */
@Configuration
public class DispatchConfiguration {

    // Creates listener containers that poll Kafka and call @KafkaListener methods.
    @Bean
    public ConcurrentKafkaListenerContainerFactory<Object, Object> kafkaListenerContainerFactory(
            ConcurrentKafkaListenerContainerFactoryConfigurer configurer, ConsumerFactory<Object, Object> consumerFactory) {
        ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
        // Apply Boot's listener settings and tell the containers how to get a Kafka client.
        configurer.configure(factory, consumerFactory);
        return factory;
    }

    // Creates the Kafka clients that connect to the broker and deserialize records.
    @Bean
    public ConsumerFactory<Object, Object> consumerFactory(KafkaProperties kafkaProperties,
            KafkaConnectionDetails connectionDetails) {
        // Start with Boot's consumer settings, including the broker connection.
        Map<String, Object> config = KafkaConfigBuilder.of(kafkaProperties)
                .consumer()
                .withConnectionDetails(connectionDetails)
                .build();
        // Jackson reads the JSON value. The outer deserializer catches failures.
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        config.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JacksonJsonDeserializer.class);
        // The package of OrderCreated becomes trusted, so __TypeId__ headers naming it are accepted.
        config.put(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, OrderCreated.class.getCanonicalName());
        return new DefaultKafkaConsumerFactory<>(config);
    }

    // Creates a KafkaTemplate that sends records to the broker.
    @Bean
    public KafkaTemplate<String, Object> kafkaTemplate(ProducerFactory<String, Object> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }

    // Creates the Kafka clients that connect to the broker and serialize records.
    @Bean
    public ProducerFactory<String, Object> producerFactory(KafkaProperties kafkaProperties,
            KafkaConnectionDetails connectionDetails) {
        // Use Boot's producer settings and broker connection.
        Map<String, Object> config = KafkaConfigBuilder.of(kafkaProperties)
                .producer()
                .withConnectionDetails(connectionDetails)
                .build();
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JacksonJsonSerializer.class);
        return new DefaultKafkaProducerFactory<>(config);
    }
}
