# Les commandes Kafka en ligne de commande

**Aide-mémoire des commandes utilisées pendant la démo de la leçon 45 *Consuming Keyed Messages*
(section 9, *Keys and Partitions*) :**

- décrire un topic et lui ajouter des partitions (section 2) ;
- voir qui lit quelle partition (section 3) ;
- envoyer des messages avec leur clé (section 4) ;
- relire des messages avec leur clé (section 5).

Tout se lance depuis **Git Bash**.

### Les étapes de la démo (1er janvier 2027)

**La démo montre la règle de la leçon :**

> même clé → même partition → même instance → traité dans l'ordre.

- Dispatch tourne en deux instances : **Dispatch1**, lancée en premier, et **Dispatch2**.
- Le topic `order.created` passe de 1 à 5 partitions, que les deux instances se partagent.
- On envoie des orders avec deux clés, `456` et `789`, et on regarde qui les lit.

| Étape | Ce qu'on fait | Ce qu'on observe | Section |
|---|---|---|---|
| 1 | décrire le topic `order.created` | 1 partition | 2 |
| 2 | passer `order.created` à 5 partitions | 5 partitions, de 0 à 4 | 2 |
| 3 | Dispatch1 tourne déjà | il reçoit tout seul les 5 partitions | 2 |
| 4 | démarrer Dispatch2 | rebalance : Dispatch1 lit 0, 1, 2 ; Dispatch2 lit 3, 4 | 3 |
| 5 | décrire le consumer group | la même répartition, vue côté Kafka | 3 |
| 6 | envoyer 3 orders avec la clé `456` | tous sur la partition 4, lus par Dispatch2, dans l'ordre | 4 |
| 7 | envoyer 2 orders avec la clé `789` | tous sur la partition 2, lus par Dispatch1, dans l'ordre | 4 |
| 8 | décrire à nouveau le consumer group | les offsets ont avancé : +3 sur la partition 4, +2 sur la 2 | 3 |
| fin | arrêter Dispatch1 | rebalance : Dispatch2 lit les 5 partitions | 3 |

## 1. Deux façons de lancer les commandes

Le broker tourne dans Docker (container `kafka440`, Kafka 4.4.0) et écoute sur `localhost:9092`.
Deux jeux d'outils savent lui parler :

| | Outils Docker | Outils Windows |
|---|---|---|
| Où | dans le container : `/opt/kafka/bin/*.sh` | sur ma machine : `C:\kafka_2.12-3.5.1\bin\windows\*.bat` |
| Version | 4.4.0, la même que le broker | 3.5.1, plus ancienne que le broker |
| Lancement | `docker exec kafka440 /opt/kafka/bin/…` | `/c/kafka_2.12-3.5.1/bin/windows/…` |
| Piège Git Bash | préfixer par `MSYS_NO_PATHCONV=1` | aucun |

Les deux donnent le même résultat. Les outils 3.5.1 affichent parfois un peu moins de colonnes :
`kafka-topics --describe` n'y montre pas `Elr` et `LastKnownElr`, que Kafka 4 a ajoutées.

### Les outils Docker : `MSYS_NO_PATHCONV=1`

Ce préfixe au nom martien se lit en trois morceaux :

| Morceau | Sens |
|---|---|
| `MSYS` | la couche de Git Bash qui fait le pont entre Unix et Windows |
| `NO_PATHCONV` | « pas de conversion de chemin » |
| `=1` | activé, et seulement pour la commande qui suit sur la même ligne |

**Le problème.** Git Bash fait croire aux programmes Unix qu'ils sont sur Unix. Pour cela, il
traduit chaque chemin qui commence par `/` en chemin Windows, avant de lancer un programme Windows
comme `docker`. Ainsi `/opt/kafka/bin/kafka-topics.sh` devient quelque chose comme
`C:/Program Files/Git/opt/kafka/bin/kafka-topics.sh`. Mais ce chemin est destiné au container,
qui est une machine Linux : chez lui, le chemin Windows n'existe pas, et la commande échoue avec une
erreur du genre `no such file or directory`.

**La solution.** `MSYS_NO_PATHCONV=1` devant la commande dit à Git Bash de laisser les chemins
tels quels : le container reçoit `/opt/kafka/bin/kafka-topics.sh`, qui existe chez lui.

```
MSYS_NO_PATHCONV=1 docker exec kafka440 \
  /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 \
  --describe \
  --topic order.created
```

### Les outils Docker : `-i` quand on envoie un message par `echo … |`

Pour envoyer un message (section 4), on écrit le message avec `echo` et on le passe à la commande
Kafka `kafka-console-producer` par un **pipe**, le `|` :

```
echo 'le message' \
  | MSYS_NO_PATHCONV=1 docker exec -i kafka440 \
    /opt/kafka/bin/kafka-console-producer.sh …
```

- `echo 'le message'` écrit le message.
- `|` le passe en entrée à la commande suivante, comme si on le tapait au clavier.
- La commande suivante est `docker exec`, qui lance le producer **dans le container**.

Le message arrive donc d'abord chez `docker`, sur ma machine. Par défaut, `docker exec` ne le
transmet pas au container : le producer ne reçoit rien et n'envoie aucun message. L'option `-i`
(*interactive*) demande à `docker` de transmettre cette entrée au producer.

### Les outils Windows : les `.bat`, pas les `.sh`

Le dossier `C:\kafka_2.12-3.5.1\bin` contient aussi des scripts Unix (`.sh`). Ils marchent dans
Git Bash, mais affichent des avertissements `log4j:WARN` : ils reconnaissent Cygwin, pas Git Bash,
et ne trouvent pas leur configuration de logs. Les `.bat` de `bin\windows` se lancent proprement
depuis Git Bash :

```
/c/kafka_2.12-3.5.1/bin/windows/kafka-topics.bat \
  --bootstrap-server localhost:9092 \
  --describe \
  --topic order.created
```

### Couper une longue commande avec `\`

Une commande longue, copiée en une seule ligne, se casse : l'écran la coupe en deux, le
copier-coller garde la coupure, et Git Bash exécute la première moitié seule. Le
`kafka-console-producer` s'est ainsi lancé sans ses options et n'a affiché que son aide.

La règle : une option par ligne, avec en fin de ligne le caractère de suite du shell, et **rien
après lui**, pas même un espace.

| Shell | Caractère de fin de ligne |
|---|---|
| Git Bash | `\` |
| PowerShell | `` ` `` (backtick) |
| cmd | `^` |

## 2. `kafka-topics` : décrire un topic, ajouter des partitions

Les exemples utilisent les outils Docker. Avec les outils Windows, la ligne
`/c/kafka_2.12-3.5.1/bin/windows/kafka-topics.bat \` remplace les deux premières lignes ; les
options restent les mêmes.

### Décrire un topic

```
MSYS_NO_PATHCONV=1 docker exec kafka440 \
  /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 \
  --describe \
  --topic order.created
```

Le résultat du 1er janvier 2027, après l'ajout de partitions (plus bas) :

```
Topic: order.created  TopicId: JySquNGqQQKxZqAgDdQvmw  PartitionCount: 5  ReplicationFactor: 1  Configs: min.insync.replicas=1
        Topic: order.created  Partition: 0  Leader: 1  Replicas: 1  Isr: 1  Elr:  LastKnownElr:
        Topic: order.created  Partition: 1  Leader: 1  Replicas: 1  Isr: 1  Elr:  LastKnownElr:
        Topic: order.created  Partition: 2  Leader: 1  Replicas: 1  Isr: 1  Elr:  LastKnownElr:
        Topic: order.created  Partition: 3  Leader: 1  Replicas: 1  Isr: 1  Elr:  LastKnownElr:
        Topic: order.created  Partition: 4  Leader: 1  Replicas: 1  Isr: 1  Elr:  LastKnownElr:
```

La première ligne décrit le topic, les suivantes ses partitions, une par ligne. Avant l'ajout, on
avait `PartitionCount: 1` et la seule ligne `Partition: 0`.

| Champ | Ce qu'il dit |
|---|---|
| `PartitionCount` | le nombre de partitions du topic |
| `ReplicationFactor` | le nombre de copies de chaque partition : 1, puisqu'on n'a qu'un broker |
| `Partition` | le numéro de la partition |
| `Leader` | le broker qui gère la partition : le broker 1, le seul |
| `Replicas` / `Isr` | les brokers qui ont une copie, et ceux dont la copie est à jour : encore le broker 1 |
| `Elr` / `LastKnownElr` | ajoutés dans Kafka 4, vides avec un seul broker : on peut les ignorer |

Sans `--topic`, la commande décrit tous les topics. `--list` à la place de `--describe` ne donne que
leurs noms.

### Ajouter des partitions

```
MSYS_NO_PATHCONV=1 docker exec kafka440 \
  /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server localhost:9092 \
  --alter \
  --topic order.created \
  --partitions 5
```

La commande n'affiche rien quand tout va bien : un nouveau `--describe` montre `PartitionCount: 5`
et cinq lignes, de `Partition: 0` à `Partition: 4`, comme le résultat plus haut.

> [!TIP]
> **Ce qu'il faut savoir avant d'ajouter des partitions**
>
> - **Le nombre de partitions ne peut qu'augmenter.** Kafka sait ajouter des partitions à un topic,
>   jamais en retirer. Pour revenir à 1 partition, il faut tout effacer : `docker compose down -v`
>   supprime le volume `kafka-data`, donc les topics, les messages et les offsets.
> - **Les anciens messages ne bougent pas.** Ils restent sur la partition 0 ; les partitions 1 à 4
>   démarrent vides.
> - **Une clé peut changer de partition.** La partition se calcule à partir de la clé et du nombre de
>   partitions : passer de 1 à 5 partitions envoie les messages suivants d'une même clé ailleurs.
>   L'ordre n'est garanti qu'à l'intérieur d'une partition, donc ajouter des partitions à un topic
>   déjà utilisé peut casser l'ordre d'une clé. Pour la démo, aucune importance.
> - **Les instances déjà lancées le remarquent toutes seules.** Dispatch tournait encore : il a rendu
>   la partition 0, rejoint le groupe et reçu les 5 partitions (un rebalance), sans redémarrage. Un
>   client relit la liste des partitions au plus tard toutes les 5 minutes (`metadata.max.age.ms`).

## 3. `kafka-consumer-groups` : qui lit quelle partition

### Décrire un consumer group

```
MSYS_NO_PATHCONV=1 docker exec kafka440 \
  /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 \
  --describe \
  --group dispatch.order.created.consumer
```

Le résultat de l'étape 8, avec Dispatch1 et Dispatch2 lancés :

```
GROUP                           TOPIC          PARTITION  CURRENT-OFFSET  LOG-END-OFFSET  LAG  CONSUMER-ID                                                                      HOST         CLIENT-ID
dispatch.order.created.consumer order.created  0          20              20              0    consumer-dispatch.order.created.consumer-1-2dc9b45c-b2b4-4afe-a3dc-7485065523fb  /172.24.0.1  consumer-dispatch.order.created.consumer-1
dispatch.order.created.consumer order.created  1          0               0               0    consumer-dispatch.order.created.consumer-1-2dc9b45c-b2b4-4afe-a3dc-7485065523fb  /172.24.0.1  consumer-dispatch.order.created.consumer-1
dispatch.order.created.consumer order.created  2          2               2               0    consumer-dispatch.order.created.consumer-1-2dc9b45c-b2b4-4afe-a3dc-7485065523fb  /172.24.0.1  consumer-dispatch.order.created.consumer-1
dispatch.order.created.consumer order.created  3          0               0               0    consumer-dispatch.order.created.consumer-1-8f467172-15e5-4b58-991c-026ff6b7de5c  /172.24.0.1  consumer-dispatch.order.created.consumer-1
dispatch.order.created.consumer order.created  4          3               3               0    consumer-dispatch.order.created.consumer-1-8f467172-15e5-4b58-991c-026ff6b7de5c  /172.24.0.1  consumer-dispatch.order.created.consumer-1
```

Une ligne par partition du topic. Les trois premières partitions ont le même `CONSUMER-ID` (Dispatch1),
les deux dernières un autre (Dispatch2).

| Champ | Ce qu'il dit |
|---|---|
| `PARTITION` | le numéro de la partition |
| `CURRENT-OFFSET` | où le groupe en est : le prochain message qu'il lira |
| `LOG-END-OFFSET` | où en est la partition : le prochain message qui y sera écrit |
| `LAG` | le retard du groupe : `LOG-END-OFFSET` moins `CURRENT-OFFSET`. 0 = tout est lu |
| `CONSUMER-ID` | l'instance qui lit la partition en ce moment |
| `HOST` | l'adresse de cette instance, vue depuis le container |
| `CLIENT-ID` | le nom du client Kafka : le même pour les deux instances, il ne permet pas de les distinguer |

Sans instance lancée, la commande dit que le groupe n'a aucun membre actif, mais garde les offsets :
c'est grâce à eux qu'une instance qui redémarre reprend là où le groupe s'était arrêté.

Kafka UI montre le même tableau : **Consumers → `dispatch.order.created.consumer`**, puis le **+**
devant le topic.

> [!TIP]
> **Quelle instance est quel consumer ?**
>
> Chaque instance de Dispatch ouvre **un** consumer dans le groupe : celui de son `@KafkaListener`.
> En rejoignant le groupe, ce consumer reçoit de Kafka un identifiant, le `memberId`, que l'instance
> écrit dans son log :
>
> ```
> Successfully joined group with generation Generation{generationId=89, memberId='consumer-dispatch.order.created.consumer-1-8f467172-15e5-4b58-991c-026ff6b7de5c', protocol='range'}
> ```
>
> Ce `memberId` est le `CONSUMER-ID` du tableau. Pour savoir quelle instance lit quelle partition, on
> cherche donc ce `memberId` dans le log de chaque instance. Le `CLIENT-ID` ne sert à rien ici :
> chaque instance numérote ses clients à partir de 1, donc tous s'appellent
> `consumer-dispatch.order.created.consumer-1`.

### Le rebalance : quand la répartition change

Kafka redistribue les partitions du groupe (un **rebalance**) chaque fois que la liste des membres ou
des partitions change. La démo en a montré les trois cas :

| Étape | Ce qui change | Répartition après |
|---|---|---|
| 3 | le topic passe de 1 à 5 partitions | Dispatch1 : 0, 1, 2, 3, 4 |
| 4 | Dispatch2 rejoint le groupe | Dispatch1 : 0, 1, 2 ; Dispatch2 : 3, 4 |
| fin | Dispatch1 s'arrête | Dispatch2 : 0, 1, 2, 3, 4 |

Chaque instance écrit sa nouvelle part dans son log :
`dispatch.order.created.consumer: partitions assigned: [order.created-3, order.created-4]`.
Une partition qui change d'instance reprend à l'offset enregistré pour le groupe : pendant la démo,
aucun message n'a été relu ni perdu.

## 4. `kafka-console-producer` : envoyer un message avec sa clé

**Le producer en ligne de commande lit une ligne, la découpe en clé et en valeur, et l'envoie sur le
topic.** C'est lui qui choisit la partition, à partir de la clé.

```
echo '456|{"orderId":"45600000-0000-0000-0000-000000000001","item":"order-1-key-456"}' \
  | MSYS_NO_PATHCONV=1 docker exec -i kafka440 \
    /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server localhost:9092 \
    --topic order.created \
    --reader-property parse.key=true \
    --reader-property 'key.separator=|'
```

- `echo '456|{…}'` : la ligne à envoyer, la clé `456`, puis `|`, puis la valeur, l'order en JSON.
- `--reader-property` : passe au lecteur de lignes les deux réglages qui suivent. Son nom dépend de
  la version des outils (tableau ci-dessous).
- `parse.key=true` : la ligne contient une clé avant la valeur.
- `key.separator=|` : la clé s'arrête au premier `|`.

| Outils | Option |
|---|---|
| Docker, Kafka 4.4 | `--reader-property`, qui remplace `--property` : l'ancienne option marche encore, mais est dépréciée |
| Windows, Kafka 3.5.1 | `--property` ; `--reader-property` n'existe pas encore |

> [!TIP]
> **Avec les outils Windows, `|` ne passe pas : prendre `#`**
>
> Le `.bat` transmet ses options à un autre `.bat` : cmd relit la ligne, prend le `|` pour un pipe
> et répond `Syntaxfehler.`, même entre quotes. Le `#` n'a pas de sens pour cmd et passe tel quel :
>
> ```
> echo '456#{"orderId":"45600000-0000-0000-0000-000000000001","item":"order-1-key-456"}' \
>   | /c/kafka_2.12-3.5.1/bin/windows/kafka-console-producer.bat \
>     --bootstrap-server localhost:9092 \
>     --topic order.created \
>     --property parse.key=true \
>     --property key.separator=#
> ```
>
> Le `|` de `echo … |` ne gêne pas : c'est Git Bash qui le lit, pas cmd.

> [!TIP]
> **Pourquoi `|` comme séparateur ?**
>
> Le séparateur par défaut est une tabulation, difficile à taper dans un `echo`. `:` marcherait
> aussi, mais il se confond avec ceux du JSON :
>
> ```
> 456:{"orderId":"4560…","item":"order-1-key-456"}   ← trois « : », lequel sépare la clé ?
> 456|{"orderId":"4560…","item":"order-1-key-456"}   ← la clé saute aux yeux
> ```

La commande n'affiche rien et se termine dès que la ligne est envoyée. Le résultat se voit dans
le log de Dispatch2 :

```
Received message: partition: 4, key: 456, payload: OrderCreated[orderId=45600000-0000-0000-0000-000000000001, item=order-1-key-456]
```

### Quelle partition pour quelle clé ?

Le producer calcule la partition à partir de la clé (l'algorithme *murmur2*) et du nombre de partitions,
jamais des messages déjà présents. Avec 5 partitions :

| Clé envoyée avec l'order | Partition choisie par le producer | Instance de Dispatch qui lit l'order |
|---|---|---|
| `456` | 4 | Dispatch2 — partitions 3, 4 |
| `789` | 2 | Dispatch1 — partitions 0, 1, 2 |

> [!TIP]
> **Kafka UI ne choisit pas la partition avec la clé**
>
> Le formulaire **Produce Message** de Kafka UI a un champ **Partition**, réglé par défaut sur
> `Partition #0`. Kafka UI envoie toujours sur cette partition, quelle que soit la clé. Pendant la
> démo, order-1 avec la clé `456` est ainsi arrivé sur la partition 0, chez Dispatch1, au lieu de la
> partition 4.
>
> Pour que la clé décide de la partition, il faut passer par le producer en ligne de commande.

## 5. `kafka-console-consumer` : relire des messages avec leur clé

**Le consumer en ligne de commande relit les messages d'un topic et les affiche, avec leur clé et
leur partition si on le lui demande.** Il ne gêne pas Dispatch : sans `--group`, il lit dans un
groupe temporaire à lui.

La commande lancée pendant la démo, avec les outils Windows, pour relire les 3 orders de la clé
`456` :

```
/c/kafka_2.12-3.5.1/bin/windows/kafka-console-consumer.bat \
  --bootstrap-server localhost:9092 \
  --topic order.created \
  --partition 4 \
  --from-beginning \
  --max-messages 3 \
  --property print.key=true \
  --property print.partition=true
```

La même commande avec les outils Docker, qui donne le même résultat :

```
MSYS_NO_PATHCONV=1 docker exec kafka440 \
  /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 \
  --topic order.created \
  --partition 4 \
  --from-beginning \
  --max-messages 3 \
  --formatter-property print.key=true \
  --formatter-property print.partition=true
```

- `--partition 4 --from-beginning` : lit la partition 4 depuis son premier message.
- `--max-messages 3` : s'arrête tout seul après 3 messages, sans Ctrl+C.
- `--property` / `--formatter-property` : passe à l'affichage les deux réglages qui suivent. Le
  nom dépend de la version des outils (tableau ci-dessous).
- `print.key=true` : affiche la clé de chaque message.
- `print.partition=true` : affiche sa partition.

| Outils | Option |
|---|---|
| Docker, Kafka 4.4 | `--formatter-property`, qui remplace `--property` : l'ancienne option marche encore, mais est dépréciée |
| Windows, Kafka 3.5.1 | `--property` ; `--formatter-property` n'existe pas encore |

La commande affiche une ligne par message, puis le nombre de messages lus :

```
Partition:4     456     {"orderId":"45600000-0000-0000-0000-000000000001","item":"order-1-key-456"}
Partition:4     456     {"orderId":"45600000-0000-0000-0000-000000000002","item":"order-2-key-456"}
Partition:4     456     {"orderId":"45600000-0000-0000-0000-000000000003","item":"order-3-key-456"}
Processed a total of 3 messages
```

Les 3 orders de la clé `456` sont sur la même partition, dans l'ordre où ils ont été envoyés : la
règle de la leçon, vue directement dans Kafka.
