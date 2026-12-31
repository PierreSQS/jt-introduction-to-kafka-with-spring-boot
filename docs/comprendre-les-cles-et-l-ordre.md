# Comprendre les clés et l'ordre des messages

## 1. En bref

> Les messages qui ont la même clé vont sur la même partition, et tous les messages d'une même
> partition sont traités par la même instance. Les messages d'une même commande sont donc tous
> traités par la même instance, dans l'ordre où ils ont été envoyés.

### Le problème : des messages qui se doublent

L'exemple du cours : trois events pour l'utilisateur Alex, envoyés dans cet ordre.

```mermaid
flowchart LR
    P["Producer"] -- "1. UserCreated" --> P0["partition 0"]
    P -- "2. UserUpdated" --> P2["partition 2"]
    P -- "3. UserDeleted" --> P1["partition 1"]
    P0 --> A["consumer A"]
    P1 --> B["consumer B (plus rapide)"]
    P2 --> C["consumer C"]
```

Sans clé, le producer répartit les messages sur les partitions. Chaque partition a son propre
consumer, qui avance à son rythme : `UserDeleted` peut être traité avant `UserCreated`, et Alex
reste abonné premium.

### La solution : une clé

Avec la clé `Alex`, le producer calcule un hash de la clé, qui désigne toujours la même partition :

```mermaid
flowchart LR
    P["Producer"] -- "1. UserCreated (clé Alex)" --> P1["partition 1"]
    P -- "2. UserUpdated (clé Alex)" --> P1
    P -- "3. UserDeleted (clé Alex)" --> P1
    P1 --> B["consumer B, seul sur la partition 1"]
```

Un seul consumer lit la partition 1, offset après offset : create, puis update, puis delete.

### Pourquoi la même instance ?

Dans un consumer group, une partition n'est attribuée qu'à un seul consumer, et ce consumer tourne
dans une seule instance du service (voir [comprendre-les-consumer-groups.md](comprendre-les-consumer-groups.md)).
Après un rebalance, une autre instance peut reprendre la partition, mais il n'y a toujours qu'un seul
consumer à la fois dessus : l'ordre reste garanti.

## 2. Le trajet de la clé dans notre code

Le Dispatch service lit la clé du `OrderCreated` reçu et la remet telle quelle sur les deux
messages qu'il envoie (commit [e80fcc1](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/e80fcc1)).

> La clé n'est **pas forcément l'orderId**. C'est l'envoyeur qui la choisit : elle regroupe les messages qui
> doivent rester dans l'ordre. Dans la leçon 45, trois orders différents partagent la clé `456` et vont tous sur
> la même partition. Le Dispatch service ne regarde pas ce que vaut la clé : il renvoie celle qu'il a reçue.

```mermaid
flowchart LR
    UI["Kafka UI<br/>clé choisie par l'envoyeur"] -- "order.created<br/>OrderCreated" --> L["listen(partition, key, orderCreated)"]
    L --> S["process(key, orderCreated)"]
    S -- "dispatch.tracking<br/>DispatchPreparing, même clé" --> T["Tracking service"]
    S -- "order.dispatched<br/>OrderDispatched, même clé" --> K["Kafka UI"]
```

### Lire la clé : `listen()`

`src/main/java/dev/lydtech/dispatch/handler/OrderCreatedHandler.java`

```java
public void listen(@Header(KafkaHeaders.RECEIVED_PARTITION) Integer partition,
                   @Header(KafkaHeaders.RECEIVED_KEY) String key,
                   @Payload OrderCreated orderCreated) {
    ...
    dispatchService.process(key, orderCreated);
```

### Renvoyer la clé : `process()`

`src/main/java/dev/lydtech/dispatch/service/DispatchService.java`

```java
kafkaProducer.send(DISPATCH_TRACKING_TOPIC, key, dispatchPreparing).get();
...
kafkaProducer.send(ORDER_DISPATCHED_TOPIC, key, orderDispatched).get();
```

### La preuve dans Kafka UI

Topic `order.dispatched`, onglet *Messages* :

| Offset | Date | Key |
|---|---|---|
| 15 | 31-12-2026, après la leçon 44 | `44440000-0000-0000-0000-000000000044` |
| 14 | 29-12-2026, avant la leçon 44 | vide |

## 3. `KEY` ou `RECEIVED_KEY` ?

`KafkaHeaders` a deux constantes pour la clé, une pour chaque sens :

| Constante | Sens | Qui s'en sert |
|---|---|---|
| `KafkaHeaders.RECEIVED_KEY` | réception | Spring la remplit avec la clé du record reçu ; `listen()` la lit |
| `KafkaHeaders.KEY` | envoi | `KafkaTemplate` la lit dans un `Message` pour en faire la clé du record |

> En une phrase : `KEY` sert quand on envoie un `Message`, `RECEIVED_KEY` quand on en reçoit un.
> Avec `send(topic, key, message)`, on n'a besoin d'aucun des deux.

### Les trois cas de notre code

1. **`listen()` reçoit** : il lit la clé avec `@Header(KafkaHeaders.RECEIVED_KEY)` (section 2).
2. **`process()` envoie avec `send(topic, key, message)`** : la clé est un paramètre, aucun header à remplir.
3. **Le test d'intégration envoie un `Message`** : la clé voyage dans un header, et c'est `KEY`.

`src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java`

```java
kafkaTemplate.send(MessageBuilder
        .withPayload(data)
        .setHeader(KafkaHeaders.TOPIC, topic)
        .setHeader(KafkaHeaders.KEY, key)      // KEY, pas RECEIVED_KEY
        .build()).get();
```

### Qui impose `KEY` ?

Ce n'est pas `MessageBuilder` : il vient de Spring Messaging et accepte n'importe quel nom de header.
C'est `KafkaTemplate.send(Message)` qui, en fabriquant le record, cherche la clé dans `KEY`, et
seulement là.

Avec `RECEIVED_KEY` à la place, rien ne plante à l'envoi : le builder accepte le header,
`KafkaTemplate` ne trouve pas `KEY`, et le record part **sans clé**, en silence. L'erreur n'apparaît
qu'à la réception (section 4).

## 4. Que se passe-t-il sans clé ?

Un message sans clé a deux conséquences : l'une vient de Kafka, l'autre de notre code.

| | Côté Kafka (le producer) | Côté Dispatch service (`listen()`) |
|---|---|---|
| Ce qui se passe | le producer choisit lui-même la partition | Spring ne trouve pas le header de la clé |
| Conséquence | plus de garantie d'ordre entre les messages d'une même commande | `listen()` n'est jamais appelé, le message est abandonné |

### Côté Dispatch service : l'essai du 31-12-2026

Message envoyé depuis Kafka UI **sans clé** sur `order.created` :

```json
{"orderId":"44440000-0000-0000-0000-000000000045","item":"no-key"}
```

Ce que montre le log du Dispatch service (et seulement lui : ni le broker, ni Kafka UI ne voient l'erreur) :

```mermaid
flowchart LR
    M["message offset 18<br/>sans clé"] --> R["Spring cherche le header<br/>kafka_receivedMessageKey"]
    R -- "absent" --> E["échec avant listen()"]
    E -- "seek sur l'offset 18<br/>et nouvelle tentative" --> R
    E -- "après 10 tentatives" --> X["ERROR, message abandonné<br/>le consumer passe au suivant"]
```

1. **10 tentatives, environ une toutes les 0,5 s** : chaque fois, `Seeking to offset 18 for partition order.created-0`
   puis `Record in retry and not yet recovered`. Le *seek* replace la position de lecture du consumer sur le
   message en échec, pour le relire.
2. **L'abandon** : `Backoff FixedBackOffExecution[interval=0, currentAttempts=10, maxAttempts=9] exhausted for order.created-0@18`.
3. **La cause** : `Missing header 'kafka_receivedMessageKey' for method parameter type [class java.lang.String]`.
   `kafka_receivedMessageKey` est le vrai nom du header derrière `KafkaHeaders.RECEIVED_KEY`.
4. **Ensuite** : le message est sauté, le consumer continue avec les suivants. Rien n'est bloqué.

> Le même échec rend le test d'intégration rouge si son helper envoie la clé avec `RECEIVED_KEY` au lieu de
> `KEY` (section 3) : le test attend 3 secondes un `DispatchPreparing` qui ne vient jamais.

C'est le gestionnaire d'erreurs par défaut de Spring Kafka (`DefaultErrorHandler`) qui fait ces tentatives :
nous n'en avons configuré aucun.

## 5. Le test vérifie-t-il la clé ?

> Les listeners **du test** exigent la clé des messages que le Dispatch service envoie.
> Si un développeur écrit ou modifie le service en envoyant un message sans clé, le test le voit et devient rouge.

Ce contrôle faisait partie de la leçon 44 et nous l'avions oublié dans
[e80fcc1](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/e80fcc1) :
il est ajouté dans un commit à part, [1d72329](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/1d72329),
pour que l'oubli reste visible.

### Où la clé est contrôlée

```mermaid
flowchart LR
    T["Test<br/>envoie OrderCreated avec clé"] -- "order.created" --> L["① listen()<br/>exige la clé"]
    L --> S["② DispatchService<br/>send(topic, key, message)"]
    S -- "order.dispatched<br/>dispatch.tracking" --> TL["③ listeners du test<br/>exigent la clé (1d72329)"]
```

| Endroit | Avant 1d72329 | Après 1d72329 |
|---|---|---|
| ① `listen()` du Dispatch service, à l'entrée | clé exigée | clé exigée |
| ③ listeners du test, à la sortie | clé **ignorée** | clé exigée, puis comparée à la clé envoyée (2759491) |

### Le trou avant 1d72329

Si le service envoyait sans clé :

```java
kafkaProducer.send(ORDER_DISPATCHED_TOPIC, orderDispatched).get();      // ② clé oubliée
```

le listener du test recevait quand même le message et comptait 1 : le test restait **vert**.

```java
void onReceiveOrderDispatched(OrderDispatched orderDispatched) {          // ③ ne demandait pas la clé
    orderDispatchedCounter.incrementAndGet();
}
```

### Le contrôle, en deux temps

| Commit | Ce que vérifie le test d'intégration |
|---|---|
| [1d72329](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/1d72329) (leçon 44) | les listeners du test exigent la clé, et la comparent à l'orderId |
| [2759491](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/2759491) (leçon 45) | la clé qui sort est **la clé envoyée**, quelle qu'elle soit |

La comparaison à l'orderId de 1d72329 ne marchait que parce que le test envoyait justement l'orderId
comme clé. La leçon 45 montre que la clé est une valeur libre : la vraie promesse du service est
« la clé qui sort = la clé qui est entrée ». Le test envoie donc maintenant `order-key-456`, une clé qui
n'a rien à voir avec l'orderId, comme dans la vidéo.

### Le code depuis 2759491

`src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java`

Les listeners du test exigent la clé et la **gardent** :

```java
AtomicReference<String> orderDispatchedKeyRef = new AtomicReference<>();

void onReceiveOrderDispatched(@Header(KafkaHeaders.RECEIVED_KEY) String key,
                              @Payload OrderDispatched orderDispatched) {
    assertThat(orderDispatched).isNotNull();
    assertThat(key).isNotNull();
    orderDispatchedKeyRef.set(key);              // dépose la clé reçue
    orderDispatchedCounter.incrementAndGet();
}
```

La méthode de test la **compare** à celle qu'elle a envoyée, une fois les messages arrivés :

```java
String key = "order-key-456";
send(ORDER_CREATED_TOPIC, key, orderCreated);
await()...untilAsserted(() -> assertThat(testListeners.orderDispatchedCounter.get()).isEqualTo(1));
assertThat(testListeners.orderDispatchedKeyRef.get()).isEqualTo(key);   // reprend la clé
```

Sans clé, le message n'atteint pas la méthode du listener (header manquant, section 4), le compteur reste
à 0 et le test devient rouge. Avec une autre clé, c'est la dernière ligne qui échoue.

### Pourquoi comparer dans la méthode de test ?

JUnit ne voit que les erreurs du **thread du test**. Les listeners tournent dans un thread de Spring Kafka.

```mermaid
sequenceDiagram
    participant T as Thread du test (JUnit)
    participant L as Thread du listener (Spring Kafka)
    T->>T: send(..., "order-key-456", ...)
    L->>L: reçoit OrderDispatched, clé "xyz"
    L->>L: orderDispatchedKeyRef.set("xyz")
    T->>T: await() : le compteur vaut 1
    T->>T: orderDispatchedKeyRef.get() donne "xyz"
    T->>T: assertThat("xyz").isEqualTo("order-key-456") échoue
```

| La comparaison se fait… | Message si la clé est fausse |
|---|---|
| dans le listener | « expected 1 but was 0 within 3 seconds » : Spring attrape l'erreur et réessaie, JUnit ne voit qu'un compteur à 0 |
| dans la méthode de test | « expected "order-key-456" but was "xyz" » : JUnit montre la vraie raison |

`AtomicReference` est la boîte partagée entre les deux threads : le listener y dépose la clé avec `set()`,
le test la reprend avec `get()`. « Atomic » garantit que le test voit la valeur déposée par l'autre thread,
comme `AtomicInteger` pour les compteurs.

### Deux filets pour le même oubli

| Test | Comment il voit l'oubli de la clé |
|---|---|
| `DispatchServiceTest` (unitaire) | avec un **mock** de `KafkaTemplate` : `verify(...).send(eq(topic), eq(key), any(...))` échoue |
| `OrderDispatchIntegrationTest` (intégration) | avec un **vrai** Kafka embarqué : la clé reçue n'est pas la clé envoyée |
