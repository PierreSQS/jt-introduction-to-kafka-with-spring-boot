# Vocabulaire Kafka - l'aide-mémoire

À relire en deux minutes après une pause. Le même document existe sur la branche `notes` des deux dépôts :
`kafka-with-spring-boot` (Dispatch service) et `kafka-with-spring-boot-tracking-service` (Tracking service).

## Les mots

| Mot | Image | Ce que c'est |
|---|---|---|
| **Topic** | l'autoroute | le canal où l'on publie, nommé en minuscules avec des points : `order.created` |
| **Partition** | une voie de l'autoroute | un découpage du topic : plus de voies, plus de lecteurs en parallèle |
| **Événement** | une voiture | le message, une classe Java en PascalCase : `OrderCreated` |
| **Clé** | la plaque qui choisit la voie | même clé (ex. `orderId`) → même partition → les messages restent dans l'ordre |
| **Groupe de consommateurs** | une équipe de péage | les consommateurs qui se partagent un topic : chaque partition est lue par **un seul** membre du groupe |

**Le topic dit où le message passe, la classe dit ce qui s'est passé.**

## Qui est qui

```mermaid
flowchart LR
    PROD["Producteur<br/>DispatchService"] -- "clé = orderId" --> T
    subgraph T["Topic dispatch.tracking = l'autoroute"]
        P0["Partition 0 = voie 0"]
        P1["Partition 1 = voie 1"]
        P2["Partition 2 = voie 2"]
    end
    subgraph G["Groupe tracking.dispatch.tracking = l'équipe de péage"]
        C1["Consommateur 1"]
        C2["Consommateur 2"]
    end
    P0 --> C1
    P1 --> C1
    P2 --> C2
```

- L'ordre n'est garanti **que sur une même voie**, jamais d'une voie à l'autre.
- Deux groupes différents lisent **chacun tous** les messages : un groupe = un service qui veut tout voir.

## Les topics du cours (le tandem Dispatch / Tracking)

```mermaid
flowchart LR
    O(("Order<br/>(envoi à la main)")) -- "order.created<br/>OrderCreated" --> D(("Dispatch"))
    D -- "order.dispatched<br/>OrderDispatched" --> O
    D -- "dispatch.tracking<br/>DispatchPreparing" --> TR(("Tracking"))
    TR -- "tracking.status<br/>TrackingStatusUpdated" --> X["personne pour l'instant"]
```

| Topic (canal) | Événement (message) | Producteur | Consommateur | Payload |
|---|---|---|---|---|
| `order.created` | `OrderCreated` | Order (envoi à la main : pas de service Order) | Dispatch | `orderId`, `item` |
| `order.dispatched` | `OrderDispatched` | Dispatch | Order (personne) | `orderId` |
| `dispatch.tracking` | `DispatchPreparing` | Dispatch | Tracking | `orderId` |
| `tracking.status` | `TrackingStatusUpdated` | Tracking | personne | `orderId`, `status` |

**Pourquoi les noms embrouillent :** les topics `order.*` portent le nom de leur événement ; `dispatch.tracking` et
`tracking.status` portent le nom de leur trajet ou de leur sujet, parce qu'ils transporteront plusieurs types
d'événements (ex. `DispatchCompleted` à côté de `DispatchPreparing`).

## Pour aller plus loin dans le cours

| Notion | Branche (dépôt `kafka-with-spring-boot`) |
|---|---|
| Groupes de consommateurs | `09-consumer-groups` |
| Clés | `10-keys` |
