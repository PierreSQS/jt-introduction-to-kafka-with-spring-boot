# Comprendre les consumer groups

Section 8 · leçon 37 (*Section Introduction*) · nos preuves des leçons 39 à 41 · séances du 22 au 25-12-2026

**Ce que nous voulons comprendre :** comment Kafka répartit les messages d'un topic entre plusieurs consumers,
ce qui se passe quand l'un d'eux tombe, et pourquoi le quiz de la section piège sur ces points.

Les citations en italique viennent du transcript de la leçon 37. Entre parenthèses, en italique : le titre de la diapo du cours.
Dans les exemples du cours, le topic `orders` a **3 partitions**.

## 1. Le plan de la leçon

| Mot du cours | En français |
|---|---|
| Throughput | débit : traiter plus de messages par seconde |
| Fault Tolerance | tolérance aux pannes |
| Scaling | montée en charge : ajouter des consumers |
| Heartbeating | battement de cœur |
| Rebalancing | redistribution des partitions |

## 2. Pourquoi des consumer groups ?

Un consumer peut lire **dans un groupe** (il partage le travail avec les autres membres) ou **seul**
(il lit son propre flux). *« The difference … is simply achieved by setting the group ID property. »*

C'est le **développeur** qui choisit, dans le code :

```java
// src/main/java/dev/lydtech/dispatch/handler/OrderCreatedHandler.java
@KafkaListener(
        topics = "order.created",                    // le topic : choisi par le développeur
        groupId = "dispatch.order.created.consumer", // le groupe : choisi par le développeur
        ...
```

**Qui décide de quoi :**

| Quoi | Qui décide | Où |
|---|---|---|
| le topic lu | le développeur | `topics = ...` |
| le groupe | le développeur | `groupId = ...` |
| les **partitions** reçues | **Kafka** | au rebalancing |

## 3. Les relations entre topic, partition, groupe et consumer

| Relation | Combien | Exemple du cours |
|---|---|---|
| topic → partitions | 1 à n ; une partition appartient à un seul topic | `orders` = 3 partitions |
| topic → groupes | 0 à n groupes lisent le même topic | `orders.dispatch` et `orders.invoicing` |
| groupe → consumers | 1 à n | 2 instances de Dispatch |
| consumer → partitions (dans son groupe) | **0 à n** | Consumer 2 lit les partitions 2 et 3 |
| partition → consumer (dans un groupe) | **exactement 1** | la partition 1 n'est jamais coupée en deux |

> **À retenir :** le groupe **partage** le travail entre ses membres ; les groupes ne partagent **rien** entre eux.

## 4. Distinct Processing : même groupe ou groupes différents ?

### Un seul consumer (*Distinct Processing*)

Dispatch est seul dans le groupe `orders` : il reçoit **les 3 partitions**.
👉 Un consumer peut lire **plusieurs** partitions.

### Deux applications dans le **même** groupe (*Distinct Processing*) : une erreur

```mermaid
flowchart LR
    subgraph T["topic orders"]
        P1["partition 1"]
        P2["partition 2"]
        P3["partition 3"]
    end
    subgraph G["groupe orders"]
        I["Invoicing"]
        D["Dispatch"]
    end
    P1 --> I
    P2 --> D
    P3 --> D
```

Invoicing et Dispatch **se partagent** les partitions. *« An event read by the dispatch service would never be read
by the invoice service »* : on facturerait des commandes jamais expédiées, *« a bad business model »*.

👉 **Même groupe = messages partagés, pas copiés.**

### Deux applications, **deux** groupes (*Distinct Processing – Separate event streams*) : la bonne solution

```mermaid
flowchart LR
    subgraph T["topic orders"]
        P1["partition 1"]
        P2["partition 2"]
        P3["partition 3"]
    end
    P1 & P2 & P3 --> I["Invoicing<br/>groupe orders.invoicing"]
    P1 & P2 & P3 --> D["Dispatch<br/>groupe orders.dispatch"]
```

*« For every partition, both the dispatch and invoicing services will receive a copy of every message. »*

👉 **Groupes différents = messages copiés.** Un groupe par application.
👉 Chaque groupe a **son propre offset enregistré** par partition : chacun avance à son rythme.
⚠️ **Un nouveau groupe démarre à la fin du topic** : il ne lit que les **nouveaux** messages
(*« the offset for that consumer group will start from the end of the log »*).

**Notre preuve (leçon 41) :** nous avons donné à Dispatch2 le groupe `dispatch.order.created.consumer2`.

- Au démarrage : `Found no committed offset`, puis `Resetting offset ... offset=13` : les 13 anciennes commandes ne sont pas retraitées.
- La commande `66666666` a été traitée **deux fois** (offsets 9 et 10 de `order.dispatched`, `processedById` différents),
  puis le tracking a écrit **deux** `TrackingStatusUpdated`.
- Deux instances de la **même** application dans deux groupes : c'est la **double consommation**, un problème.

## 5. Throughput & Scaling : plusieurs instances dans le même groupe

### Un consumer trop lent (*Throughput – Single Consumer*)

- Il arrive plus de messages que Dispatch ne peut en traiter.
- **Rien n'est perdu** : avec le *pull model*, c'est le consumer qui **va chercher** ses messages (le *polling*), à son rythme.
- Le prix à payer, c'est la **latence** : dans kafka-ui, la colonne *Consumer Lag* grossit.

### Ajouter des instances (*Throughput – Multiple Consumers*, *Throughput & Scaling*)

Toutes les instances de Dispatch sont dans le **même** groupe `orders.dispatch` :

```mermaid
flowchart LR
    subgraph S2["2 instances"]
        direction LR
        a1["partition 1"] --> A1["Dispatch 1"]
        a2["partition 2"] --> A2["Dispatch 2"]
        a3["partition 3"] --> A2
    end
    subgraph S3["3 instances"]
        direction LR
        b1["partition 1"] --> B1["Dispatch 1"]
        b2["partition 2"] --> B2["Dispatch 2"]
        b3["partition 3"] --> B3["Dispatch 3"]
    end
    subgraph S4["4 instances"]
        direction LR
        c1["partition 1"] --> C1["Dispatch 1"]
        c2["partition 2"] --> C2["Dispatch 2"]
        c3["partition 3"] --> C3["Dispatch 3"]
        C4["Dispatch 4<br/>(rien, elle attend)"]
    end
```

Les quatre règles que montre ce schéma, une par une :

**Règle 1 : une partition va à un seul consumer du groupe.** Elle n'est jamais coupée en deux.
*« Only a single consumer can be assigned to a partition »*

```mermaid
flowchart LR
    p2["partition 2"] --> d2["Dispatch 2"]
    p2 -. "jamais" .-x d1["Dispatch 1"]
```

**Règle 2 : un consumer reçoit 0, 1 ou plusieurs partitions.**

```mermaid
flowchart LR
    p2["partition 2"] --> d2["Dispatch 2<br/>2 partitions"]
    p3["partition 3"] --> d2
    d4["Dispatch 4<br/>0 partition"]
```

**Règle 3 : consumers actifs au maximum = nombre de partitions.** Au-delà, les instances attendent
et servent de **remplaçantes** (voir le failover, section 7).
*« We can only scale to as many consumers as we have partitions »*

```mermaid
flowchart LR
    t["3 partitions"] --> a["3 Dispatch actifs"]
    t -. "rien" .-> w["Dispatch 4 attend"]
```

**Règle 4 : chaque arrivée d'instance déclenche un rebalancing.** Les partitions sont redistribuées.

```mermaid
flowchart LR
    avant["Avant<br/>Dispatch 1 : partitions 1, 2, 3"] -- "Dispatch 2 arrive" --> apres["Après<br/>Dispatch 1 : partition 1<br/>Dispatch 2 : partitions 2, 3"]
```

Ici, le **même** groupe est le bon choix : ce sont des copies de **la même** application, qui font le même travail.

**Notre preuve (leçon 39) :** 2 instances pour **1** seule partition (`order.created`).

- Dispatch1 : `partitions assigned: [order.created-0]`
- Dispatch2 : `partitions assigned: []` (elle attend)
- `kafka-consumer-groups --describe --members` : 2 membres, `#PARTITIONS` 1 et 0

## 6. Fault Tolerance : comment le broker voit qu'un consumer est tombé

*« Well, there are two ways. Heart beating and polling. »*

| Mécanisme | Ce qu'il vérifie | Délai par défaut |
|---|---|---|
| **Heartbeat** ❤️ | le consumer est **vivant** : il envoie « je suis là », le broker répond 👍 | `session.timeout.ms` = 45 s |
| **Poll interval** | le consumer **travaille encore** : il vient chercher des messages | `max.poll.interval.ms` = 5 min |

- Le heartbeat tourne dans **son propre fil d'exécution** (*Heartbeat Thread*) : le cœur peut battre alors que le
  traitement est bloqué. Le *poll interval* détecte ce cas : *« The heartbeat may still be working, but if a consumer
  has stopped asking for events, then the broker assumes something is wrong. »*
- **La tolérance** : le broker n'abandonne pas un consumer au premier heartbeat manqué,
  *« so that issues such as network glitches are survivable »*.

| Arrêt du consumer | Le broker est prévenu… | Pause |
|---|---|---|
| propre (`Ctrl+C`) | tout de suite (`LeaveGroup request` dans le log) | très courte (25 ms à notre leçon 40) |
| panne (le heartbeat s'arrête) | à la fin de la tolérance | environ 45 s |

## 7. Rebalancing : redistribuer les partitions

*« Rebalancing means that the broker will redistribute the partitions associated with lost consumer to active consumers. »*

### Ce qui le déclenche (*Fault Tolerance & Rebalancing*)

**Règle 5 : un rebalancing, c'est toujours un changement dans la liste des consumers du groupe.** Une panne de broker ne change pas cette liste : pas de rebalancing.

| Sur la diapo | Ce qui se passe |
|---|---|
| New Consumer | un consumer **rejoint** le groupe |
| Dead Consumer | un consumer **quitte** le groupe ou s'arrête |
| Lost Consumer | le broker **croit** qu'un consumer est mort (heartbeat ou poll interval) |

⚠️ Une **panne de broker** ne change pas la liste des consumers : **pas de rebalancing** (le piège de la question 8 du quiz).

### Le failover, ou relais (*Fault Tolerance & Rebalancing*)

```mermaid
flowchart LR
    subgraph A["avant"]
        A1["partition 1"] --> C1["Consumer 1"]
        A2["partition 2"] --> C2["Consumer 2"]
        A3["partition 3"] --> C2
    end
    subgraph B["après la perte de Consumer 1"]
        B1["partition 1"] --> D2["Consumer 2"]
        B2["partition 2"] --> D2
        B3["partition 3"] --> D2
    end
    A --> B
```

Consumer 2 reprend la partition 1 **à l'offset enregistré du groupe** : il ne relit rien, il ne saute rien.
Si Consumer 1 redémarre, c'est un *New Consumer* : nouveau rebalancing, retour à la répartition du départ.

### Il y a toujours une pause

Pendant le rebalancing, **personne ne lit** les partitions concernées :

| Étape | Partition 1 lue par… |
|---|---|
| 1. Consumer 1 quitte le groupe | personne ⏸️ |
| 2. le broker remarque le départ | personne ⏸️ |
| 3. le broker redistribue la partition 1 à Consumer 2 | personne ⏸️ |
| 4. Consumer 2 demande l'offset enregistré du groupe | personne ⏸️ |
| 5. Consumer 2 lit | Consumer 2 ▶️ |

*« Rebalancing … does come at a cost of halting processing for the affected topic partitions. »*

### Et si le groupe n'a qu'un seul consumer ?

| Groupe | Un consumer tombe |
|---|---|
| plusieurs consumers | un autre **prend le relais**, après une courte pause |
| **un seul** consumer | **personne** ne lit, jusqu'au retour d'un consumer avec le même `groupId` |

*« In either case, no events are lost. The log continues to record events, but the offset is unchanged. »*

**Notre preuve (leçon 40) :** Dispatch2 (`processedById = 71477ea2`) traite la commande `44444444`, puis s'arrête avec `Ctrl+C`.
En 25 ms, Dispatch1 reçoit `[order.created-0]`, reprend à `offset=12` et traite la commande `55555555`
(`processedById = c24a8439`). Dans kafka-ui, *Num Of Members* passe de 2 à 1.

## 8. Où Kafka garde l'offset de chaque groupe

Kafka range l'offset enregistré de chaque groupe dans un topic **interne** : `__consumer_offsets`
(50 partitions, *Clean Up Policy* : **COMPACT**). Chaque groupe est toujours rangé dans **la même** partition de ce topic.
C'est ce qui permet à **n'importe quel** membre du groupe de reprendre là où un autre s'est arrêté.

**Notre preuve (24-12-2026) :** dans kafka-ui, `dispatch.order.created.consumer2` est dans la partition 2,
`dispatch.order.created.consumer` dans la 4, `tracking.dispatch.tracking` dans la 40.
À la suppression du groupe `consumer2`, Kafka a écrit deux messages à valeur vide (des *tombstones*),
et le broker a écrit dans son log : `The following groups were deleted: dispatch.order.created.consumer2. A total of 1 offsets were removed.`

## 9. Le résumé du coach (*Consumer Groups – Summing up*)

| Point du résumé | À retenir |
|---|---|
| Distinct & Parallel Processing | groupes **différents** = copie de tout ; **même** groupe = partage |
| Fault Tolerance | un autre membre du groupe **prend le relais** |
| Scaling | consumers actifs au maximum = **nombre de partitions** |
| Heartbeat / Poll Interval | les deux façons de détecter une panne |
| Rebalancing Strategy | la façon de redistribuer : chez nous `range` ; le nouveau protocole est le sujet de [Dispatch #11](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/issues/11) (H5) |
| **Pause in Processing** | un rebalancing **arrête** la lecture des partitions concernées |

⚠️ Trop de rebalancings (par exemple des consumers instables qui tombent souvent) ralentissent tout le système :
*« employ good monitoring tools and spot the issue in advance »*.

## 10. Les pièges du quiz

| Question | Le mot piège | La bonne réponse | Section |
|---|---|---|---|
| 1. deux consumers, même topic, groupes différents | — | ils reçoivent **les mêmes** messages | 4 |
| 2. applications séparées | — | **vrai** : un groupe par application | 4 |
| 3. d'où lire dans une partition | « the consumer group hands the next batch » | l'offset est enregistré **par groupe** | 8 |
| 4. plus de consumers que de partitions | « the same partition » | **faux** : le surplus reste inactif | 5 |
| 5. détecter un consumer en panne | « acknowledge its membership » (n'existe pas) | heartbeat et poll interval | 6 |
| 6. le rebalancing aboutit à… | « new topics », « new groups » | une **redistribution des partitions** | 7 |
| 7. le rebalancing garantit… | — | les partitions d'un consumer en panne vont aux actifs | 7 |
| 8. ce qui ne déclenche **pas** de rebalancing | **« not »** | la **panne d'un broker** | 7, Règle 5 |
| 9. un consumer quitte un groupe de plusieurs | **« immediately »** | une **pause**, jusqu'à la réattribution | 7 |
| 10. plusieurs consumers, même groupe | **« only ever »** one partition | le **failover** vers un autre membre | 3, 7 |

## Voir aussi

- Les mots de Kafka : [vocabulaire-kafka.md](vocabulaire-kafka.md)
- La suite, garder les messages d'une commande dans l'ordre avec une clé : [comprendre-les-cles-et-l-ordre.md](comprendre-les-cles-et-l-ordre.md)
- Le commit de la section : [`de53b86`](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/commit/de53b86) et son commentaire
- Le nouveau protocole de rebalancing : [Dispatch #11](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot/issues/11) (H5)
