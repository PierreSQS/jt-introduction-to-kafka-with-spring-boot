# Comprendre `CompletableFuture` (le martien)

## 1. Le principe

| Étape | Ce qui se passe |
|---|---|
| `send()` | te rend la boîte tout de suite, encore **vide** |
| Kafka répond | Spring Kafka dépose dans la boîte un **résultat** ou une **erreur** |
| `.get()` | **ouvre** la boîte ; si elle est encore vide, il **attend** |

Une seule image : **un future est une boîte**.

```
 send()                 Kafka répond                .get() ouvre la boîte

                     ┌─► 📦 résultat  ───────────►  ✅ donne le résultat
 📦 vide  ───────────┤
                     └─► 📦 erreur    ───────────►  💥 lance l'erreur
```

| Expression | Ce que ça veut dire |
|---|---|
| « future réussi » | la boîte contient un résultat : `.get()` te le donne |
| « future en échec » | la boîte contient une erreur : `.get()` la lance (dans une `ExecutionException`) |
| « l'erreur attend dans le future » | l'erreur est dans la boîte, mais personne ne l'a encore ouverte : **rien ne se passe** |

Le dernier point est le plus important, et tu peux le voir en quatre lignes :

```java
CompletableFuture<String> boite = CompletableFuture.failedFuture(new RuntimeException("Kafka send failed"));

System.out.println("Tout va bien");   // s'affiche : l'erreur est dans la boîte, fermée
boite.get();                          // on ouvre : ExecutionException !
System.out.println("Jamais affiché");
```

## 2. Le martien dans notre code

Dans `DispatchService.process()`, il y a deux envois, donc **deux boîtes** :

| Boîte | Message envoyé | Vers le topic |
|---|---|---|
| 1 | `DispatchPreparing` | `dispatch.tracking` |
| 2 | `OrderDispatched` | `order.dispatched` |

Chaque boîte est ouverte tout de suite avec `.get()` :

```java
kafkaProducer.send(DISPATCH_TRACKING_TOPIC, dispatchPreparing).get();   // boîte 1
kafkaProducer.send(ORDER_DISPATCHED_TOPIC, orderDispatched).get();      // boîte 2
```

```
 boîte 1 ──.get()──┬─► ✅ résultat ──► boîte 2 ──.get()──┬─► ✅ résultat ──► process() se termine
                   │                                     │
                   └─► 💥 erreur                         └─► 💥 erreur
                       on sort de process(),                 on sort de process()
                       pas de boîte 2
```

## 3. Le martien dans le test `process_SendFutureFails`

**La question du test :** si la boîte 2 contient une erreur, est-ce que `process()` la signale ?

Il n'y a pas de vrai Kafka dans ce test : c'est le test qui fournit les boîtes.

| Boîte | Ce que le test fournit | Code |
|---|---|---|
| 1 | une **boîte factice** : rien dedans, son `.get()` répond `null` par défaut, sans erreur | `mock(CompletableFuture.class)` |
| 2 | une vraie boîte avec une **erreur** dedans | `CompletableFuture.failedFuture(sendFailure)` |

```
 boîte 1 ──.get()──► ✅ ──► boîte 2 ──.get()──► 💥 l'erreur sort de process() ──► test vert
```

**Le piège :** au début, le test ne disait rien de la boîte 1. Il était vert par chance :

| Boîte 1 oubliée dans le test | `.get()` | Test |
|---|---|---|
| Mockito fournit une boîte sans erreur (cas réel) | ✅ | vert |
| Mockito aurait pu rendre `null`, donc pas de boîte | 💥 `NullPointerException` | rouge |

**À retenir :** dans un test, on fournit soi-même **toutes** les boîtes.
