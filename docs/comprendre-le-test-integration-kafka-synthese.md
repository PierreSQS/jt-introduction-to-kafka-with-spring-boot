# Comprendre le test d’intégration Kafka de Dispatch — synthèse H4

- **Section du cours :** Section 7, chapitre 36
- **Ticket :** H4, [Dispatch #10](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/issues/10)
- **Branche :** `09-consumer-groups-sb420`, commit [`692ce48`](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/692ce489984f092eeedd49e95cbdb2f3eb5862f3)
- **Code :** [le test](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/test/java/dev/lydtech/dispatch/integration/OrderDispatchIntegrationTest.java)

> [!NOTE]
> **Cette note explique le test de la branche `09-consumer-groups-sb420`.**
> Depuis la branche `10-keys-sb421`, le test envoie aussi une clé et vérifie qu'elle revient
> inchangée : voir la [section 5 de la note sur les clés](comprendre-les-cles-et-l-ordre.md#5-le-test-vérifie-t-il-la-clé-).

`OrderDispatchIntegrationTest` démarre l’application Dispatch et un broker Kafka embarqué. Il publie une commande et vérifie que les deux listeners du test observent chacun un message en sortie.

## 1. Le trajet d’une commande

```text
Le test publie OrderCreated
          |
          v
 [order.created] -> OrderCreatedHandler.listen() -> DispatchService.process()
                                                            |
                  +-----------------------------------------+-------------------------+
                  v                                                                   v
          1. DispatchPreparing                                               2. OrderDispatched
          [dispatch.tracking]                                                [order.dispatched]
                  |                                                                   |
          Listener du test -> compteur +1                                    Listener du test -> compteur +1
```

Le service attend le résultat du premier envoi avec `.get()` avant d’effectuer le second. Les deux listeners du test lisent les sorties sur des threads distincts.

## 2. Le code, bloc par bloc

| Lignes | Bloc | Ce qu’il apporte |
|---|---|---|
| 35–38 | Annotations de classe | `@SpringBootTest` charge le contexte de Dispatch. `@EmbeddedKafka` demande au support de test Spring Kafka de démarrer le broker. Le profil `test` indique dans `application-test.properties` que `spring.kafka.bootstrap-servers` prend l’adresse publiée dans `spring.embedded.kafka.brokers`. |
| 45–55 | `@Autowired` | Le test reçoit le bean qui porte les compteurs, le broker qui fournit le nombre de partitions par topic, le registre des conteneurs et le `KafkaTemplate` qui envoie la commande. |
| 57–65 | `setUp()` | Remet les deux compteurs à zéro, puis attend que chacun des trois conteneurs ait le nombre de partitions attendu. Cette attente réduit le risque d’envoyer trop tôt avec `latest`. Le consommateur peut encore être en train d’initialiser sa position de lecture quand l’attente se termine. |
| 67–73 | `TestConfig` | La classe imbriquée `@TestConfiguration` complète la configuration de l’application. Une classe imbriquée `@Configuration` peut servir de configuration principale du test. Le cours indique explicitement les classes à charger via `@SpringBootTest(classes = …)`. |
| 75–96 | `KafkaTestListeners` | Le `@Bean` donne à Spring une instance dont il détecte les deux méthodes `@KafkaListener`. Le test reçoit cette même instance. Les threads des listeners incrémentent chacun leur compteur avec `incrementAndGet()`. Awaitility lit ces compteurs avec `get()`. `AtomicInteger` garantit la visibilité entre les threads et l’atomicité de chaque incrément. |
| 99–112 | `testOrderDispatchFlow()` | Construit un `OrderCreated`, l’envoie à `order.created`, puis attend que chaque compteur vaille `1`. Les assertions portent sur les compteurs. Le test unitaire `DispatchServiceTest` vérifie les topics et les types envoyés. Aucun de ces tests ne vérifie l’`orderId`. On a observé le même `orderId` de bout en bout dans les logs. |
| 114–120 | `send(...)` | Construit le message Spring avec la commande comme contenu et `KafkaHeaders.TOPIC` comme destination. Le `.get()` attend le résultat de l’envoi à Kafka. Une exception à cet endroit interrompt le test avant le premier `await()`. |

> **Point à retenir\*** — Les tests de la classe réutilisent le même contexte Spring. Après le dernier test, Spring ferme ce contexte. C’est le rôle de `@DirtiesContext(AFTER_CLASS)`. La fermeture arrête aussi le broker embarqué.

### Relire une attente Awaitility

```java
await().atMost(3, TimeUnit.SECONDS).pollDelay(100, TimeUnit.MILLISECONDS)
        .untilAsserted(() -> assertThat(testListeners.dispatchPreparingCounter.get()).isEqualTo(1));
```

1. Attendre **100 ms** avant la première vérification.
2. Lire le compteur. L’attente se termine dès que l’assertion **« le compteur vaut 1 »** réussit.
3. En cas d’échec, réessayer **toutes les 100 ms avec l’intervalle par défaut**, dans une limite totale de **3 s**, délai initial compris.

Le test fait ensuite une deuxième attente, cette fois avec une limite de **1 s** pour `OrderDispatched`. Un doublon arrivé après la réussite d’une assertion peut lui échapper.

### Pourquoi Jackson lit trois types de messages

```java
config.put(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, OrderCreated.class.getCanonicalName());
```

À la lecture, le désérialiseur se sert de l’en-tête `__TypeId__` ajouté par le sérialiseur. Cet en-tête indique la classe Java du message. Si l’information de type manque, le désérialiseur essaie `OrderCreated`. Spring Kafka ajoute le package du type par défaut, `dev.lydtech.dispatch.message`, à ses packages de confiance. `DispatchPreparing` et `OrderDispatched` vivent dans ce même package. [Configuration Kafka, ligne 54](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/blob/692ce489984f092eeedd49e95cbdb2f3eb5862f3/src/main/java/dev/lydtech/dispatch/configuration/DispatchConfiguration.java#L54)

> **Point à retenir\*** — `KafkaHeaders.TOPIC` indique où envoyer le message. `__TypeId__` indique quel type Java utiliser à la lecture. `OrderCreated` est le type de repli.

## 3. Retrouver le scénario dans les logs IntelliJ

Dans la fenêtre **Run**, sélectionner **`testOrderDispatchFlow`** dans l’arbre. Dans notre exécution, la sortie copiée depuis la vue de la classe contenait surtout le démarrage et la fermeture. La sélection de la méthode a rendu visibles l’adhésion aux groupes, l’attribution des partitions et le trajet de la commande.

| Repère | Ce qu’il nous apprend |
|---|---|
| `EXTERNAL … READY` et `STARTING to STARTED` | Le broker est prêt côté clients. Ici, ils utilisent `localhost:57471`. Le port `57470` est celui du contrôleur KRaft. |
| `Sent auto-creation request`, puis `UNKNOWN_TOPIC_OR_PARTITION` | Une demande de création est partie alors que le topic est encore inconnu du consommateur. `CreateTopics … SUCCESS` confirme ensuite la création. Le ticket signale aussi des `TOPIC_ALREADY_EXISTS` lors de demandes concurrentes dans l’exécution qu’il décrit. |
| `__consumer_offsets … numPartitions=50 … SUCCESS` | Kafka crée le topic interne qui stocke notamment les offsets enregistrés par les groupes. Les tentatives `JoinGroup failed` avec `NOT_COORDINATOR` arrivent pendant son initialisation. Les consommateurs redécouvrent le même broker et réessaient. |
| `Successfully joined group` et `generationId=1` | `consumer-KafkaIntegrationTest-3`, abonné à `dispatch.tracking`, rejoint le groupe avant `-2` dans cette exécution. Le suffixe du `clientId` suit l’ordre de création des clients. La génération suit les changements dans le groupe. |
| `partitions assigned` | Avec `range`, l’attribution se fait topic par topic. Chaque listener de sortie est seul abonné à son topic dans le groupe `KafkaIntegrationTest` et reçoit ses deux partitions. Le conteneur enregistre l’attribution dans sa liste interne, que lit `waitForAssignment()`. Cette attente peut donc se terminer avant l’initialisation de la position de lecture signalée par `Resetting offset`, et avant le log `partitions assigned`. C’est pourquoi `Running Order Dispatch Integration Test` peut apparaître avant ce dernier log. |
| `Resetting offset … FetchPosition{offset=0, …}` | Pour la partition affichée, le consommateur choisit de commencer à lire à `0`. La partition est encore vide au moment où il applique `latest`. |
| `Sent …` et `Received …` | `Sent` confirme la réussite d’un envoi. `Received` confirme que le listener a effectivement lu le message. On peut suivre le même `orderId` de la commande jusqu’aux deux sorties. |
| `Preparing to rebalance … reason: explicit LeaveGroup` | Ce rebalance est déclenché par le départ d’un membre pendant la fermeture. Le champ `reason` permet de distinguer cet événement du rebalance qui a suivi l’arrivée du deuxième listener. |

> **Point à retenir\*** — `auto.offset.reset` est le paramètre. `latest` est sa valeur. L’offset réellement choisi dépend de l’état de la partition à cet instant. Pour une partition neuve et vide, ce sera `0`. Si elle contient déjà un seul message à l’offset `0`, le consommateur partira de `1`.

## Validation

`testOrderDispatchFlow()` a réussi dans IntelliJ pendant la séance H4. Le commentaire de clôture confirme que les **9 tests** ont réussi avec `./mvnw clean verify` sur `09-consumer-groups-sb420`. [Validation du ticket H4](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/issues/10#issuecomment-8155252173)
