# Configurer les beans Kafka

Section 5, chapitre 30 · *Spring Bean Configuration* · `05-beans-sb420`

Au chapitre 29, on expliquait à Spring Boot **comment lire une valeur Kafka** avec trois propriétés dans `application.properties`. Au chapitre 30, on place ces trois réglages dans une classe Java, `KafkaConfig`, et on déclare les deux fabriques qui les font entrer en jeu. Le comportement attendu reste le même. [Commit de la leçon et son commentaire](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/85510c4fbabeef873990fd21cd7961f6d6134d58#commitcomment-214273709)

## Deux fabriques, deux rôles

Un **bean** est un objet que Spring crée et met à disposition. Dans `KafkaConfig`, chaque méthode `@Bean` crée une fabrique. Spring passe la première fabrique en argument de la seconde.

| Bean | À quoi sert-il ? |
| --- | --- |
| `consumerFactory` | Crée les clients Kafka. Elle leur donne les réglages de connexion au broker et indique comment désérialiser les messages. |
| `kafkaListenerContainerFactory` | Crée le conteneur du listener. Ce conteneur obtient un client auprès de `consumerFactory`, lit les messages et appelle `OrderCreatedHandler`. |

`@KafkaListener` nomme explicitement `kafkaListenerContainerFactory`. Ce nom est aussi celui recherché par défaut par Spring Kafka. L’écrire ici permet de voir le lien entre le listener et le bean déclaré dans `KafkaConfig`. [Documentation de `@KafkaListener`](https://docs.spring.io/spring-kafka/reference/kafka/receiving-messages/listener-annotation.html)

```mermaid
flowchart LR
    A["@KafkaListener sur OrderCreatedHandler"] -->|choisit| B["kafkaListenerContainerFactory"]
    B -->|crée| C["Conteneur du listener"]
    C -->|demande un client à| D["consumerFactory"]
    D -->|crée| E["Client Kafka avec ses désérialiseurs"]
```

## Ce qui a changé dans la configuration

| Chapitre 29 dans `application.properties` | Chapitre 30 dans `KafkaConfig` |
| --- | --- |
| `spring.kafka.consumer.value-deserializer` | `ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG` sélectionne `ErrorHandlingDeserializer`. |
| `spring.kafka.consumer.properties.spring.deserializer.value.delegate.class` | `ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS` sélectionne `JacksonJsonDeserializer` comme délégué. |
| `spring.kafka.consumer.properties.spring.json.value.default.type` | `JacksonJsonDeserializer.VALUE_DEFAULT_TYPE` indique `OrderCreated` comme type par défaut. |

`ErrorHandlingDeserializer` confie la lecture du JSON à Jackson 3. Si Jackson échoue, il place les détails de l’erreur dans un en-tête Kafka. Le conteneur peut alors traiter cet échec avant d’appeler le listener. [Documentation sur `ErrorHandlingDeserializer`](https://docs.spring.io/spring-kafka/reference/kafka/serdes.html#using-errorhandlingdeserializer)

## Ce que Spring Boot continue de fournir

L’adresse du broker garde la propriété standard `spring.kafka.bootstrap-servers`. Le cours repart d’une carte de réglages construite à la main. Ici, `KafkaConfigBuilder`, introduit dans Spring Boot 4.2, part des réglages que Boot a déjà lus. On y ajoute les trois choix de désérialisation. De même, `ConcurrentKafkaListenerContainerFactoryConfigurer` applique les réglages de Boot à la fabrique de conteneurs déclarée dans la leçon. [Documentation du configurer Spring Boot](https://docs.spring.io/spring-boot/api/java/org/springframework/boot/kafka/autoconfigure/ConcurrentKafkaListenerContainerFactoryConfigurer.html)

## Ce que l’essai a montré

Le test `DispatchApplicationTests` a confirmé que le contexte Spring démarre. L’essai avec Kafka embarqué a ensuite vérifié que les deux beans proviennent de `KafkaConfig`, puis a envoyé deux messages sur `order.created`, partition 0.

| Offset | Message | Résultat observé |
| --- | --- | --- |
| 0 | JSON mal formé | Le gestionnaire par défaut a journalisé l’erreur et écarté le message sans nouvelle tentative. |
| 1 | Événement `OrderCreated` valide | `OrderCreatedHandler` a reçu l’événement. |
