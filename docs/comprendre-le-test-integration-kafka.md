# Comprendre le test d'intégration `OrderDispatchIntegrationTest`

- **Section du cours :** Section 7, chapitre 36
- **Ticket :** H4, [Dispatch #10](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/issues/10)
- **Branche :** `09-consumer-groups-sb420`, commit [`692ce48`](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/692ce489984f092eeedd49e95cbdb2f3eb5862f3)
- **Code :** [le test](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java) · [`application-test.properties`](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/resources/application-test.properties)

> [!NOTE]
> **Cette note explique le test de la branche `09-consumer-groups-sb420`.**
> Depuis la branche `10-keys-sb421`, le test envoie aussi une clé et vérifie qu'elle revient
> inchangée : voir la [section 5 de la note sur les clés](comprendre-les-cles-et-l-ordre.md#5-le-test-vérifie-t-il-la-clé-).

## 1. Les schémas

### Vue d'ensemble : qui vit où

```mermaid
flowchart LR
    subgraph JVM["Une seule JVM : le test + toute l'application dispatch (même contexte Spring)"]
        T["testOrderDispatchFlow()<br/>send(...) avec kafkaTemplate"]

        subgraph K["Broker Kafka embarqué (@EmbeddedKafka)"]
            OC[("order.created")]
            DT[("dispatch.tracking")]
            OD[("order.dispatched")]
        end

        H["OrderCreatedHandler<br/>→ DispatchService.process()<br/>group: dispatch.order.created.consumer"]

        subgraph L["KafkaTestListeners (bean de test)<br/>group: KafkaIntegrationTest"]
            L1["onReceiveDispatchTracking()<br/>dispatchPreparingCounter + 1"]
            L2["onReceiveOrderDispatched()<br/>orderDispatchedCounter + 1"]
        end

        A["await() : les deux compteurs = 1 ?"]
    end

    T -- "① OrderCreated" --> OC
    OC -- "② lu par" --> H
    H -- "③ DispatchPreparing" --> DT
    H -- "④ OrderDispatched" --> OD
    DT -- "⑤ lu par" --> L1
    OD -- "⑥ lu par" --> L2
    L1 -. "⑦ lit le compteur" .-> A
    L2 -. "⑦ lit le compteur" .-> A
```

### Le trajet pas à pas : qui fait quoi, dans quel ordre

```
   LE TEST             testOrderDispatchFlow()
                                 │ ① OrderCreated
                                 ▼
   KAFKA EMBARQUÉ         [ order.created ]
                                 │ ②
                                 ▼
   L'APPLI             OrderCreatedHandler.listen()
   (vrai code)                   │
                                 ▼
                       DispatchService.process()
                          │                   │
                    ③ d'abord            ④ ensuite
                 DispatchPreparing     OrderDispatched
                          │                   │
                          ▼                   ▼
   KAFKA EMBARQUÉ  [ dispatch.tracking ]  [ order.dispatched ]
                          │ ⑤                 │ ⑥
                          ▼                   ▼
   LE TEST           compteur + 1        compteur + 1
   (KafkaTestListeners)   │                   │
                          └─── ⑦ await() ─────┘
                         les deux = 1 ? → test vert
```

④ part seulement quand ③ est confirmé par Kafka : `.get()` attend entre les deux.

| Étape | Qui | Quoi | Topic |
|---|---|---|---|
| ① | le test | envoie `OrderCreated` | `order.created` |
| ② | `OrderCreatedHandler` (le vrai code de l'appli) | lit `OrderCreated`, appelle `DispatchService.process()` | `order.created` |
| ③ | `DispatchService` | envoie `DispatchPreparing` | `dispatch.tracking` |
| ④ | `DispatchService` | envoie `OrderDispatched` | `order.dispatched` |
| ⑤ ⑥ | `KafkaTestListeners` (code du test) | lisent chaque message et ajoutent 1 à leur compteur | `dispatch.tracking`, `order.dispatched` |
| ⑦ | le test | attend que chaque compteur vaille 1 | — |

## 2. Le code, découpé en 7 blocs (A à G)

| Bloc | Lignes | Code | Ce qu'il fait, en une phrase |
|---|---|---|---|
| **A** | [35–38](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L35-L38) | les 4 annotations de la classe | démarrent l'appli **et** un broker Kafka embarqué, branchés l'un sur l'autre |
| **A'** | [fichier](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/resources/application-test.properties) | `application-test.properties` | « ton Kafka, c'est le broker embarqué », et non `localhost:9092` |
| **B** | [41–43](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L41-L43) | les 3 constantes de topics | l'entrée `order.created` et les deux sorties du schéma |
| **C** | [45–55](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L45-L55) | 4 `@Autowired` | le test **emprunte** les beans déjà démarrés, dont le **même** `kafkaTemplate` que `DispatchService` |
| **D** | [57–65](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L57-L65) | `@BeforeEach setUp()` | compteurs à 0, puis attend que **les 3 listeners** aient leurs partitions |
| **E** | [67–96](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L67-L96) | `TestConfig` + `KafkaTestListeners` | ajoute un bean avec 2 `@KafkaListener` : les « oreilles » du test (⑤ ⑥) |
| **F** | [99–112](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L99-L112) | `testOrderDispatchFlow()` | dépose la commande (①), puis **attend** que chaque compteur vaille 1 (⑦) |
| **G** | [114–120](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java#L114-L120) | `send(...)` | envoie avec le topic en header ; `.get()` attend que le broker ait reçu le message |

Le fil rouge : **A, A' et C** préparent la scène (l'appli et le broker), **E** pose les oreilles, **D** vérifie qu'elles écoutent, **F et G** jouent le scénario ① → ⑦.

### Bloc A : la classe, 4 annotations

```java
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("test")
@EmbeddedKafka(controlledShutdown = true)
class OrderDispatchIntegrationTest {
```

| Annotation | Ce qu'elle fait |
|---|---|
| `@SpringBootTest` | démarre **toute** l'application dispatch, comme `./mvnw spring-boot:run` : handler, service, config Kafka |
| `@EmbeddedKafka` | démarre un **vrai broker Kafka** dans la JVM du test, sans Docker |
| `@ActiveProfiles("test")` | charge `application-test.properties`, qui branche l'appli sur ce broker (voir bloc A') |
| `@DirtiesContext(AFTER_CLASS)` | jette l'application et le broker après la classe |

### Bloc A' : le fichier `application-test.properties`

```properties
spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}
```

`@EmbeddedKafka` publie l'adresse de son broker dans `spring.embedded.kafka.brokers`. Cette ligne dit à l'appli : « ton Kafka, c'est celui-là », et non plus `localhost:9092`.

### Bloc B : les noms des topics

```java
private static final String ORDER_CREATED_TOPIC = "order.created";
private static final String ORDER_DISPATCHED_TOPIC = "order.dispatched";
private static final String DISPATCH_TRACKING_TOPIC = "dispatch.tracking";
```

Le topic d'entrée, puis les deux topics de sortie du schéma.

### Bloc C : ce que le test emprunte à Spring

```java
@Autowired KafkaTestListeners testListeners;                         // nos 2 listeners de test et leurs compteurs
@Autowired EmbeddedKafkaBroker embeddedKafkaBroker;                  // le broker embarqué
@Autowired KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry; // la liste de TOUS les @KafkaListener
@Autowired KafkaTemplate<String, Object> kafkaTemplate;              // le producer de l'appli
```

Le test ne crée **rien** lui-même : il reprend les beans déjà démarrés. Le `kafkaTemplate` est celui de `DispatchConfiguration`, le même que celui de `DispatchService`.

### Bloc D : avant le test (`@BeforeEach`)

```java
testListeners.dispatchPreparingCounter.set(0);
testListeners.orderDispatchedCounter.set(0);

kafkaListenerEndpointRegistry.getListenerContainers().forEach(container ->
        ContainerTestUtils.waitForAssignment(container, embeddedKafkaBroker.getPartitionsPerTopic()));
```

1. Les compteurs repartent de 0.
2. On attend que **chacun des 3 listeners** (celui de l'appli sur `order.created` et nos 2 listeners de test) ait reçu ses partitions : 2 par topic, le défaut de `@EmbeddedKafka`. Tant qu'un listener n'a pas ses partitions, il ne lit rien.

### Bloc E : les listeners de test

```java
@TestConfiguration
static class TestConfig {
    @Bean
    KafkaTestListeners kafkaTestListeners() { return new KafkaTestListeners(); }
}

public static class KafkaTestListeners {
    AtomicInteger dispatchPreparingCounter = new AtomicInteger();
    AtomicInteger orderDispatchedCounter = new AtomicInteger();

    @KafkaListener(groupId = "KafkaIntegrationTest", topics = ORDER_DISPATCHED_TOPIC)
    void onReceiveOrderDispatched(OrderDispatched orderDispatched) { ... orderDispatchedCounter.incrementAndGet(); }

    @KafkaListener(groupId = "KafkaIntegrationTest", topics = DISPATCH_TRACKING_TOPIC)
    void onReceiveDispatchTracking(DispatchPreparing dispatchPreparing) { ... dispatchPreparingCounter.incrementAndGet(); }
}
```

- `TestConfig` ajoute **un bean de plus** à l'application : `KafkaTestListeners`. Spring ne lit les `@KafkaListener` que sur des beans, d'où ce détour.
- Chaque listener écoute **un** topic de sortie et ajoute 1 à **son** compteur. Ce sont les « oreilles » du test, en bas du schéma (⑤ ⑥).
- Ils n'indiquent pas de `containerFactory` : ils prennent celle de l'appli (`kafkaListenerContainerFactory`).

### Bloc F : le test lui-même

```java
OrderCreated orderCreated = TestEventData.buildOrderCreatedEvent();

send(ORDER_CREATED_TOPIC, orderCreated);                                         // ①

await().atMost(3, TimeUnit.SECONDS).pollDelay(100, TimeUnit.MILLISECONDS)
        .untilAsserted(() -> assertThat(testListeners.dispatchPreparingCounter.get()).isEqualTo(1)); // ⑦
await().atMost(1, TimeUnit.SECONDS).pollDelay(100, TimeUnit.MILLISECONDS)
        .untilAsserted(() -> assertThat(testListeners.orderDispatchedCounter.get()).isEqualTo(1));   // ⑦
```

1. On fabrique une commande et on la dépose dans `order.created` (①).
2. On **attend** : on revérifie le compteur `DispatchPreparing` pendant au plus 3 s, jusqu'à ce qu'il vaille 1.
3. Puis le compteur `OrderDispatched`, pendant au plus 1 s : il arrive juste après, puisque ④ suit ③.

### Bloc G : la méthode d'envoi

```java
private void send(String topic, Object data) throws Exception {
    kafkaTemplate.send(MessageBuilder
            .withPayload(data)
            .setHeader(KafkaHeaders.TOPIC, topic)
            .build()).get();
}
```

- Le message porte le topic dans un header (`KafkaHeaders.TOPIC`).
- `.get()` attend que le broker ait **reçu** le message, comme dans `DispatchService`. Si l'envoi échoue, le test échoue tout de suite, avec la vraie erreur.

## 3. Les 8 questions du ticket

**Q1. Pourquoi `AtomicInteger` et pas un simple `int` ? Qui incrémente, qui lit ? Pourquoi un compteur ?**

Deux threads se partagent le compteur : le thread du listener (un thread Kafka du conteneur) **écrit**, et le thread qui fait `await()` **lit**. Avec un simple `int`, rien ne garantit que le lecteur voie la nouvelle valeur. `AtomicInteger` garantit qu'il la voit, et que `+ 1` ne se perd pas. On compte, parce qu'un compteur suffit à prouver qu'un message de chaque type est **bien sorti**.

⚠️ **Le contenu n'est vérifié nulle part.** Ce test compte les messages. `DispatchServiceTest` vérifie seulement le **topic** et le **type** des envois (`any(DispatchPreparing.class)`, `any(OrderDispatched.class)`). Que le même `orderId` traverse toute la chaîne, on ne le voit que **dans les logs** (section 4, phase 4).

⚠️ Un compteur à 1 prouve **au moins un** message **au moment où l'on regarde**, pas **exactement un** : `await()` s'arrête dès que le compteur vaut 1, donc un doublon arrivé 10 ms plus tard passerait inaperçu.

**Q2. Qui démarre le broker embarqué, et comment l'appli le trouve-t-elle ?**

Spring Kafka lit `@EmbeddedKafka` **avant** de démarrer l'appli. Il lance le broker, l'enregistre comme bean `EmbeddedKafkaBroker`, et publie son adresse dans `spring.embedded.kafka.brokers`. L'appli le trouve grâce à `application-test.properties` : `spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}`.

**Q3. Pourquoi `@TestConfiguration` et pas `@Configuration` ?**

`@TestConfiguration` **ajoute** des beans à l'application normale. Une classe interne `@Configuration` la **remplacerait** : `@SpringBootTest` ne chercherait plus `@SpringBootApplication`, et l'appli ne démarrerait pas. C'est pour ça que le cours, qui utilise `@Configuration`, doit lister à la main les classes à charger dans `@SpringBootTest(classes = …)`.

**Q4. À quoi sert `KafkaTestListeners`, et pourquoi doit-il être un bean ?**

*Le problème : `@KafkaListener` n'est qu'une étiquette posée sur une méthode.* Toute seule, l'annotation ne fait rien. Il faut que **quelqu'un** la lise et crée, pour chaque méthode annotée, un **conteneur de listener** : c'est lui qui crée le consumer Kafka, rejoint le groupe et appelle la méthode à chaque message. Ce « quelqu'un » est un composant de Spring Kafka (`KafkaListenerAnnotationBeanPostProcessor`). Il inspecte **chaque bean** que Spring crée, et **rien d'autre**.

| `KafkaTestListeners` est… | Que se passe-t-il ? | Résultat |
|---|---|---|
| **un bean** (notre code) | Spring le crée, Spring Kafka voit les 2 `@KafkaListener` et démarre 2 conteneurs | les compteurs montent → **vert** |
| **une classe ordinaire**, faite avec `new` | personne ne regarde ses annotations, aucun conteneur, aucun consumer | compteurs à 0 → `await()` abandonne après 3 s → **rouge** |

```java
@TestConfiguration
static class TestConfig {
    @Bean
    KafkaTestListeners kafkaTestListeners() { return new KafkaTestListeners(); }   // ① en fait un bean
}

@Autowired
KafkaTestListeners testListeners;                                                // ② le test reçoit CE bean
```

- **①** fait de la classe un bean : Spring crée **une** instance, et Spring Kafka démarre ses 2 listeners.
- **②** donne au test **la même instance** que celle dont les listeners augmentent les compteurs. Avec `new KafkaTestListeners()`, le test lirait **d'autres** compteurs, toujours à 0.

```
bean KafkaTestListeners ◄── les listeners écrivent ici (compteur + 1)
        ▲
        └── @Autowired : le test lit ICI  ✅      (avec new : une autre boîte, toujours 0 ❌)
```

- *Pourquoi pas les `@KafkaListener` directement dans la classe de test ?* Elle est créée par **JUnit**, pas comme un bean du contexte : Spring y injecte les `@Autowired`, mais Spring Kafka n'y cherche pas de `@KafkaListener`.
- *Pourquoi `static` ?* Une classe interne non `static` a besoin d'une instance de la classe de test pour exister ; Spring ne pourrait pas la créer seul.

**Q5. Pourquoi attendre l'attribution des partitions (`waitForAssignment`) avant d'envoyer ?**

*Le problème : un listener n'écoute pas dès sa création.* Au démarrage, chacun des 3 listeners doit d'abord **rejoindre son groupe**, puis **recevoir ses partitions** (1 à 1,5 s selon les runs, le temps que Kafka crée `__consumer_offsets`). Ensuite, il cherche son offset commité. Il n'y en a **pas** (premier démarrage), donc `auto.offset.reset = latest` le place **à la fin** du topic.

Sans attente :
```
temps ──────────────────────────────────────────────────────────►
test       send(OrderCreated) ──► order.created : offset 0
listener        ...rejoint le groupe...  partitions reçues
                                         pas d'offset commité → latest
                                         position = fin du topic = offset 1
                                         → l'offset 0 est déjà passé : RATÉ
compteur   reste à 0 → test ROUGE
```

Avec `waitForAssignment` :
```
listener   ...rejoint le groupe...  partitions reçues → waitForAssignment rend la main
                                    puis, ~50 ms plus tard : position = offset 0 (topic vide)
test                                                 send(OrderCreated) ──► offset 0
listener                                             lit l'offset 0 ✅
```

```java
kafkaListenerEndpointRegistry.getListenerContainers().forEach(container ->
        ContainerTestUtils.waitForAssignment(container, embeddedKafkaBroker.getPartitionsPerTopic()));
```
« Pour **chaque** listener (celui de l'appli et nos 2 de test), attends qu'il ait ses 2 partitions. » Sans cette attente, le test est parfois vert, parfois rouge : un test **instable**.

⚠️ **`waitForAssignment` réduit le risque, il ne le supprime pas.** Il attend l'**attribution** des partitions, pas le **placement** à l'offset. Dans Spring Kafka (`KafkaMessageListenerContainer.onPartitionsAssigned`), le conteneur enregistre d'abord les partitions, puis seulement après cherche l'offset commité et place le consumer (`Resetting offset`). Dans notre run, cette fenêtre dure environ **50 ms** (`Found no committed offset` à 46.839, `Resetting offset` à 46.890). Un message envoyé dans cette fenêtre serait raté. En pratique, le test envoie plus tard, mais c'est une marge, pas une garantie.

`latest` est une **règle**, pas un offset fixe : « commence à la fin de la partition, telle qu'elle est maintenant ». Partition vide → offset 0 ; un message déjà à l'offset 0 → offset 1, et ce message est raté.

**Q6. Pourquoi `await()` au lieu d'une simple assertion ?**

*Le problème : `send(...).get()` revient trop tôt pour vérifier.* `.get()` attend seulement que le broker ait **reçu** `OrderCreated` (①). Toute la suite, de ② à ⑥, se passe **ensuite**, sur d'autres threads.

Avec une simple assertion :
```
temps ──────────────────────────────────────────────────────────►
test       ① send().get() ✓   assertThat(compteur).isEqualTo(1)  → compteur = 0 → ROUGE
appli                          ② lit... ③ envoie... ⑤ compteur = 1   (trop tard, le test a déjà conclu)
```

Avec `await()` :
```
test       ① send().get() ✓   vérifie : 0 ✗ ... 100 ms ... 0 ✗ ... 100 ms ... 1 ✓ → VERT
appli                          ② ... ③ ... ⑤ compteur = 1
```

| Morceau | Signification |
|---|---|
| `pollDelay(100 ms)` | première vérification après 100 ms |
| `untilAsserted(...)` | refait l'assertion jusqu'à ce qu'elle passe |
| `atMost(3 s)` | au-delà, abandon : test rouge, avec la dernière erreur |
| 3 s, puis 1 s | le 1ᵉʳ `await` couvre **toute** la chaîne ①→⑤ ; le 2ᵉ attend seulement ⑥, qui arrive juste après |

Pourquoi pas `Thread.sleep(3000)` ? Le `sleep` attend **toujours** 3 s, même quand tout est fini en 50 ms. `await()` s'arrête **dès** que c'est vrai.

*Q5 et Q6 sont deux moitiés du même problème, l'asynchrone : Q5 protège l'**avant** (ne pas envoyer avant que l'on écoute), Q6 protège l'**après** (ne pas conclure avant que tout soit arrivé).*

**Q7. Que change `@DirtiesContext(AFTER_CLASS)` ?**

Spring garde en cache le contexte d'une classe de test, pour le réutiliser dans les suivantes. Ici, on le **jette** après la classe : l'appli, ses listeners et le broker s'arrêtent. Les autres classes de test ne tombent donc pas sur des listeners qui tournent encore et sur un broker qui n'est plus le leur.

**Q8. Pourquoi les listeners de test reçoivent `DispatchPreparing` et `OrderDispatched`, alors que la `consumerFactory` lit `OrderCreated` par défaut ?**

Ta supposition, notée dans le ticket : *« Spring Kafka fait confiance au package du default type, `dev.lydtech.dispatch.message`, où vivent les trois messages. »* Elle est **juste** (vérifiée dans H3). Il manquait seulement le rôle du header `__TypeId__`. Le mécanisme complet :
1. le serializer de `DispatchService` colle sur chaque message le header `__TypeId__`, avec le nom complet de la classe (`dev.lydtech.dispatch.message.DispatchPreparing`) ;
2. `VALUE_DEFAULT_TYPE = OrderCreated` rend **trusted** le package `dev.lydtech.dispatch.message`, où vivent les trois messages ; ← **ta supposition**
3. le deserializer suit donc le header et crée la bonne classe. Le default type ne sert **que** quand il n'y a pas de header, comme pour les messages de `order.created` envoyés à la main.

Ne pas confondre deux headers : `KafkaHeaders.TOPIC` (bloc G) dit **où envoyer** le message, `__TypeId__` dit **quelle classe** créer à la lecture.

## 4. Ce que montrent les logs (run du 27-12-2026, 23:44, vert)

Les lignes importantes, raccourcies : heure, niveau, **[thread]**, message.

**Qui est qui, d'après le thread :**

| Thread | Qui |
|---|---|
| `[main]` | le test (JUnit) |
| `[...merClient-0-C-1]` | le listener de l'appli, `OrderCreatedHandler` (id `orderConsumerClient`) |
| `[...ntainer#0-0-C-1]` | listener de test `onReceiveOrderDispatched` |
| `[...ntainer#1-0-C-1]` | listener de test `onReceiveDispatchTracking` |

Quatre threads différents : c'est la preuve concrète de Q1, Q5 et Q6.

### Phase 1 : le démarrage (environ 1,2 s)

```
23:44:45.720 INFO [main] Started OrderDispatchIntegrationTest in 5.247 seconds
23:44:45.861 INFO [0-event-handler] CreateTopics result(s): CreatableTopic(name='__consumer_offsets', numPartitions=50, ...
23:44:45.896 WARN [channel-manager] Auto topic creation failed for order.created with error 'TOPIC_ALREADY_EXISTS'
23:44:46.088 INFO [ntainer#1-0-C-1] Group coordinator localhost:65442 ... is unavailable or invalid due to cause: error response NOT_COORDINATOR.
```

- **`__consumer_offsets`** n'existe pas sur un broker neuf : Kafka le crée quand le premier consumer cherche son groupe, puis met quelques centaines de ms à charger ses 50 partitions.
- Pendant ce temps, les consumers lisent **`NOT_COORDINATOR`** et réessaient (39 lignes de 46.041 à 46.771) : du bruit INFO, pas une erreur.
- **`TOPIC_ALREADY_EXISTS`** (WARN) : les topics sont créés au premier accès (2 partitions chacun) ; deux demandes pour `order.created` arrivent ensemble, la seconde échoue. Sans conséquence.

### Phase 2 : les groupes et les partitions

```
23:44:46.809 INFO [ntainer#1-0-C-1] [groupId=KafkaIntegrationTest] Successfully joined group with generation Generation{generationId=1, protocol='range'}
23:44:46.809 INFO [ntainer#0-0-C-1] [groupId=KafkaIntegrationTest] Successfully joined group with generation Generation{generationId=1, protocol='range'}
23:44:46.819 INFO [ntainer#1-0-C-1] Finished assignment for group at generation 1:
                  {consumer-KafkaIntegrationTest-3=Assignment(partitions=[dispatch.tracking-0, dispatch.tracking-1]),
                   consumer-KafkaIntegrationTest-2=Assignment(partitions=[order.dispatched-0, order.dispatched-1])}
23:44:46.869 INFO [merClient-0-C-1] [groupId=dispatch.order.created.consumer] Finished assignment for group at generation 1:
                  {consumer-dispatch.order.created.consumer-1=Assignment(partitions=[order.created-0, order.created-1])}
```

- **2 groupes** : `KafkaIntegrationTest` (les 2 listeners de test) et `dispatch.order.created.consumer` (l'appli).
- Les 2 listeners de test partagent un groupe mais **pas le même topic** : `range` répartit topic par topic, chacun reçoit les 2 partitions de **son** topic.
- **Rebalance : pas à chaque run.** Ici, les 2 listeners de test ont rejoint le groupe **ensemble**, en génération 1. Dans le run noté dans le ticket, le second était en retard : génération 1 avec un membre, puis génération 2 avec deux. Ça dépend du hasard du démarrage.
- **Un 2ᵉ rebalance, à la fin, à chaque run** : quand `@DirtiesContext` ferme l'appli, les 3 listeners envoient un `LeaveGroup` (« je m'en vais », comme Ctrl+C en Section 8), d'où `Preparing to rebalance group KafkaIntegrationTest … (reason: explicit LeaveGroup request)` à 47.504. Sans effet : le test est déjà vert depuis 47.243. Le champ `reason` distingue les deux rebalances.

> **Encadré : le coordinateur et `LeaveGroup`**
>
> Pour chaque consumer group, **un broker** joue le **chef du groupe** : le coordinateur. Le nom du groupe donne un numéro de partition de `__consumer_offsets`, et le broker qui porte cette partition devient le coordinateur :
>
> ```
> [GroupCoordinator id=0 topic=__consumer_offsets partition=10] [Group KafkaIntegrationTest] ...
> [GroupCoordinator id=0 topic=__consumer_offsets partition=4]  [Group dispatch.order.created.consumer] ...
> ```
>
> | Tâche | Comment |
> |---|---|
> | savoir **qui est là** | chaque membre envoie un **heartbeat** régulier (« je suis vivant ») |
> | **répartir** les partitions | **rebalance** et nouvelle génération quand un membre arrive ou part |
> | garder les **offsets** | dans **sa** partition de `__consumer_offsets` |
>
> `LeaveGroup` est un message **adressé au coordinateur** :
>
> ```
> Départ PROPRE (fermeture, Ctrl+C)                 Départ BRUTAL (crash, kill -9)
> consumer ── LeaveGroup ──► coordinateur           consumer ✖ (plus de heartbeats)
>             « je m'en vais »                       coordinateur attend...
> coordinateur : rebalance tout de suite (~ms)       ... session.timeout.ms = 45 s
>                                                    puis : rebalance
> ```
>
> Ici : `LeaveGroup` à 47.499, rebalance préparé à 47.504, **5 ms** plus tard. Et les `NOT_COORDINATOR` de la phase 1 voulaient dire « le chef n'est pas encore prêt » : `__consumer_offsets` était encore en train de se charger.

### Phase 3 : où chaque consumer commence à lire (`latest`)

```
23:44:46.839 INFO [ntainer#1-0-C-1] Found no committed offset for partition dispatch.tracking-1
23:44:46.890 INFO [merClient-0-C-1] Resetting offset for partition order.created-0 to position FetchPosition{offset=0, ...
23:44:46.903 INFO [ntainer#0-0-C-1] KafkaIntegrationTest: partitions assigned: [order.dispatched-0, order.dispatched-1]
23:44:46.903 INFO [merClient-0-C-1] dispatch.order.created.consumer: partitions assigned: [order.created-0, order.created-1]
23:44:46.903 INFO [ntainer#1-0-C-1] KafkaIntegrationTest: partitions assigned: [dispatch.tracking-0, dispatch.tracking-1]
```

- **`Found no committed offset`** : premier démarrage, aucun offset commité.
- **`Resetting offset … offset=0`** : `latest` place le consumer à la fin de la partition ; elle est vide, donc offset 0.
- **`partitions assigned`** (×3, l'ordre des lignes n'est pas garanti) : le conteneur écrit ce log à la fin de son traitement. `waitForAssignment` (bloc D), lui, peut rendre la main **plus tôt**, dès que les partitions sont enregistrées, avant même le `Resetting offset` (voir Q5). Ici, le dernier reset arrive **59 ms** avant l'envoi (190 ms dans le run du ticket) : la marge est courte.

### Phase 4 : le scénario ① → ⑥ (30 ms)

```
23:44:46.949 INFO [main]            Running Order Dispatch Integration Test                     ← ① le test envoie
23:44:47.213 INFO [merClient-0-C-1] Received message: payload: OrderCreated[orderId=03063494-…]  ← ② l'appli lit
23:44:47.227 INFO [merClient-0-C-1] Sent DispatchPreparing: payload: DispatchPreparing[…]         ← ③
23:44:47.231 INFO [ntainer#1-0-C-1] Received DispatchTracking event: DispatchPreparing[…]          ← ⑤ compteur + 1
23:44:47.239 INFO [merClient-0-C-1] Sent OrderDispatched: payload: OrderDispatched[…]             ← ④ après ③
23:44:47.243 INFO [ntainer#0-0-C-1] Received OrderDispatched event: OrderDispatched[…]             ← ⑥ compteur + 1
```

- On suit **le même `orderId`** (`03063494-…`) de l'entrée jusqu'aux deux sorties.
- **④ part après ③** (47.239 après 47.227) : le `.get()` de `DispatchService` attend la confirmation de ③.
- ⑤ arrive **avant** ④ : les listeners de test tournent sur leurs propres threads, en parallèle de l'appli.

## 5. À retenir

1. **Le test ne touche jamais `DispatchService`** : il dépose un message à l'entrée et observe les sorties. Entre les deux, c'est le vrai code de l'appli, avec un vrai broker. *(schémas)*
2. **Tout est asynchrone** : être prêt **avant** d'envoyer (`waitForAssignment`), savoir **attendre** après (`await()`). *(Q5, Q6)*
3. **Un compteur à 1 prouve « au moins un », pas « exactement un »** : `await()` s'arrête au premier 1. *(Q1)*
4. **Un `@KafkaListener` ne fonctionne que sur un bean**, et le test doit lire **ce même** bean. *(Q4)*
5. **`@TestConfiguration` ajoute** des beans à l'appli ; une classe interne `@Configuration` la **remplacerait**. *(Q3)*
6. **Deux headers, deux rôles** : `KafkaHeaders.TOPIC` dit où envoyer, `__TypeId__` dit quelle classe lire ; `VALUE_DEFAULT_TYPE` sert de repli **et** rend le package trusted. *(Q8)*
7. **`latest` est une règle, pas un offset** : partition vide → 0 ; un message déjà là → on commence après lui. *(Q5)*
