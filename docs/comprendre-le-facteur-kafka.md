# Comprendre comment un message arrive jusqu'à `listen(...)` (le facteur)

Hard core H1 · [Dispatch #2](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/issues/2) · séance du 17-12-2026

## 1. Le contexte

**Ce que nous voulons comprendre : notre classe de configuration `DispatchConfiguration`, côté réception des messages.**

Elle déclare deux beans :

```java
// Bean 1
@Bean
public ConcurrentKafkaListenerContainerFactory<Object, Object> kafkaListenerContainerFactory(
        ConcurrentKafkaListenerContainerFactoryConfigurer configurer, ConsumerFactory<Object, Object> consumerFactory) {
    ConcurrentKafkaListenerContainerFactory<Object, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
    configurer.configure(factory, consumerFactory);
    return factory;
}

// Bean 2
@Bean
public ConsumerFactory<Object, Object> consumerFactory(KafkaProperties kafkaProperties,
        KafkaConnectionDetails connectionDetails) {
    Map<String, Object> config = KafkaConfigBuilder.of(kafkaProperties)
            .consumer()
            .withConnectionDetails(connectionDetails)
            .build();
    config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
    config.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JacksonJsonDeserializer.class);
    config.put(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, OrderCreated.class.getCanonicalName());
    return new DefaultKafkaConsumerFactory<>(config);
}
```

Et dans `OrderCreatedHandler`, la méthode qui reçoit les messages du topic `order.created` nomme le bean 1 :

```java
@KafkaListener(
        id = "orderConsumerClient",
        topics = "order.created",
        groupId = "dispatch.order.created.consumer",
        containerFactory = "kafkaListenerContainerFactory"
)
public void listen(OrderCreated orderCreated) { ... }
```

**Les questions :** à quoi servent ces deux beans ? Et puisque personne n'appelle `listen(...)` dans notre code, comment un message arrive-t-il jusqu'à elle ?

## 2. Le schéma

```mermaid
%%{init: {"themeVariables": {"fontSize": "13px"}, "flowchart": {"nodeSpacing": 20, "rankSpacing": 25, "padding": 6}}}%%
flowchart LR
    LF["Listener container factory"] -->|"1. Creates"| LC["Listener container"]
    LC -->|"2. Requests a consumer"| CF["Consumer factory"]
    CF -->|"3. Creates"| C["Consumer<br/>(Kafka client)"]
    LC -->|"4. Calls poll()"| C
    C -->|"5. Returns records"| LC
    LC -->|"6. Delivers a valid OrderCreated"| H["OrderCreatedHandler"]
```

## 3. Qui est qui

| Dans l'image | En vrai | Fourni par | Son rôle |
|---|---|---|---|
| 🏤 la poste, 📬 la boîte postale | Kafka, le topic `order.created` | Kafka | garde les messages, sous forme d'octets |
| 🏢 l'agence | `kafkaListenerContainerFactory` | notre bean | crée **un facteur par** `@KafkaListener`, au démarrage |
| 🚴 le facteur | le *listener container* | Spring Kafka | appelle `poll()` en boucle, puis `listen(...)` |
| 🧰 la boîte à outils | le *consumer* (`KafkaConsumer`) | Kafka | parle à Kafka, ne connaît ni Spring ni `listen(...)` |
| 🏭 l'atelier | `consumerFactory` | notre bean | fabrique la boîte à outils : l'adresse de Kafka + le traducteur |
| 🏠 la maison | `listen(...)` | notre code | se réveille à chaque message, traite l'Order |

**À retenir : la boîte à outils parle à Kafka, le facteur parle à notre code.**

```
          1. poll()                    2. donne les messages      3. appelle listen(orderCreated)
 Kafka  ◄──────────── 🧰 consumer  ──────────────────► 🚴 facteur ──────────────────► 🏠 listen(...)
        ────────────►
          les messages, en octets
          traduits en OrderCreated
```

| Flèche | Ce qui passe |
|---|---|
| 1. `poll()` | le facteur, à travers la boîte à outils, demande à Kafka : « du courrier ? » ; Kafka répond avec les messages, que la boîte à outils traduit en `OrderCreated` |
| 2. donne les messages | la boîte à outils rend les `OrderCreated` au facteur |
| 3. appelle `listen(...)` | le facteur appelle `listen(...)` une fois par message |

## 4. Le principe

```
 AU DÉMARRAGE (une fois)
   🏢 agence ──── engage ────► 🚴 facteur
   🏭 atelier ─── fabrique ──► 🧰 sa boîte à outils

 ENSUITE (en boucle)
   🚴 facteur ── « du courrier ? » ──► 📬 Kafka
   🚴 facteur ◄──── les messages ───── 📬 Kafka
   🚴 facteur ─────── appelle ───────► 🏠 listen(orderCreated)
```

**À retenir : un facteur va chercher nos messages à la poste.**

```
        KAFKA                     │            NOTRE APPLICATION (Spring)
        (dans Docker)             │            (le service dispatch, en Java)
                                  │
  🏤 la poste                     │     🏢 l'agence
     📬 topic order.created       │         │ ①
                                  │         ▼
        ✉️ messages        ◄── ② ─┼──────  🚴 le facteur
                           ─── ③ ─┼─────►   │
                                  │         │ ④
                                  │         ▼
                                  │       🏠 listen(orderCreated)
```

| N° | Ce qui se passe | Quand |
|---|---|---|
| ① | l'agence engage le facteur | une fois, au démarrage |
| ② | le facteur demande à Kafka « du courrier ? » : c'est le `poll()` | en boucle |
| ③ | Kafka rend les messages au facteur | en boucle |
| ④ | le facteur appelle `listen(...)`, une fois par message | en boucle |

**À retenir : Kafka ne vient jamais vers nous. C'est toujours notre application qui va vers Kafka.**

## 5. La traduction des messages

**Le traducteur (*deserializer*) transforme le JSON en objet `OrderCreated`. Si le JSON est mal formé, c'est la traduction qui échoue, pas la réception.**

```mermaid
%%{init: {"themeVariables": {"fontSize": "13px"}, "flowchart": {"nodeSpacing": 20, "rankSpacing": 25, "padding": 6}}}%%
flowchart LR
    A["Record from order.created"] --> B["ErrorHandlingDeserializer"]
    B --> C["JacksonJsonDeserializer (Jackson 3)"]
    C -->|Valid JSON| D["OrderCreatedHandler receives OrderCreated"]
    C -->|Deserialization fails| E["DefaultErrorHandler logs and skips the record"]
    E --> F["Consumer continues on the same partition"]
```

| Qui | Ce qu'il fait |
|---|---|
| 🛟 `ErrorHandlingDeserializer`, le filet | attrape l'erreur de traduction : la boîte à outils ne plante pas |
| 🚴 le facteur | voit l'étiquette « traduction ratée » et **n'appelle pas** `listen(...)` |
| 🧯 `DefaultErrorHandler` | écrit l'erreur dans le log, ne réessaie pas, passe au message suivant |

Sans le filet : ***poison pill***. Le facteur retomberait sans fin sur le même message, et les bons messages derrière resteraient bloqués.

## 6. La démo : les résultats

| Message envoyé sur `order.created` | Code appelé | Résultat dans le log |
|---|---|---|
| ☠️ offset 8 : `{"orderId": "Dispatch #2 - poison pill` | `OrderCreatedHandler.listen()` **n'est pas appelé** ; `DefaultErrorHandler` prend le message | `DefaultErrorHandler … exhausted for order.created-0@8` |
| ✉️ offset 9 : `{"orderId":"3f2b8c1e-7a4d-4e9b-9c55-1d2e3f4a5b6c","item":"Dispatch #2 - demo Claude - message valide"}` | `OrderCreatedHandler.listen()`, puis `DispatchService.process()` | `Received message`, puis `Sent DispatchPreparing` et `Sent OrderDispatched` |

Kafka ne sait pas qu'un message est pourri : il ne lit jamais les octets. Seul le log du service dispatch le montre.

## 7. Mots appris en chemin

| Mot de Kafka UI | En clair |
|---|---|
| **offset** | le numéro d'un message dans la partition |
| **End offset** | le numéro que portera le prochain message qui arrivera |
| **Current Offset** | le numéro du prochain message que le facteur ira chercher |
| **Lag** | le nombre de messages qui attendent le facteur |

| Sujet | À retenir |
|---|---|
| sérialiser / désérialiser | objet → octets pour envoyer ; octets → objet pour recevoir |
| JSON et octets | les octets **sont** le JSON : JSON est la langue, les octets sont l'encre |
| JSON ou Avro | deux langues différentes : l'envoyeur et le receveur doivent utiliser la même |
| key et value | key = l'étiquette de l'enveloppe, value = le contenu ; chacune a son *serializer* |
| classes `Default…` | l'implémentation standard d'une interface, avec des comportements par défaut : on la règle, on ne la remplace pas |
| log `ProducerConfig values` | montre nos réglages (`bootstrap.servers`, `value.serializer`) à côté des valeurs par défaut |

**Pour plus tard :** la *Dead Letter Topic* (Udemy section 12, branche `13-dlt`), et les clés (branche `10-keys`).

Voir aussi : [configurer-les-beans-kafka.md](configurer-les-beans-kafka.md), le code des deux beans au chapitre 30.
