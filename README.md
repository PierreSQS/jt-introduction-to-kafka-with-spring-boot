# My notes - index

This branch, `notes`, holds my **personal notes**: what I learn, written with Claude Code,
while following John Thompson's *Introduction to Kafka with Spring Boot* course on Udemy.

- `notes` holds **notes only**: no code, no `pom.xml`, no Maven wrapper. It is an orphan branch
  (it shares no history with the code branches) and is never merged.
- `notes` is the **single source of truth**: a lesson branch may link to a note, never copy it.
- It is opened in its own folder, the worktree `_worktrees/kafka-with-spring-boot-notes`,
  so the code checkout never has to switch branches.

## Words used in this index

| Word | Meaning |
|---|---|
| **lesson branch** | One branch per lecture, named after JT's branch plus a suffix, e.g. `01-initial-sb420`. The number at the start is **JT's branch index**, not the Udemy chapter number. Never merged into `main`. |
| **`-sbNNN` suffix** | The Spring Boot version of the branch: `-sb420` = Spring Boot 4.2.0. |
| **commit prefix** | `SecNN_ChapNN:` names the Udemy lecture, e.g. `Sec05_Chap25:`; `-X` marks our own additions. |

## Notes

| Topic | Note |
|---|---|
| Working with Claude Code | [docs/travailler-avec-claude-code.md](docs/travailler-avec-claude-code.md) - who reads `AGENTS.md` / `.claude/rules`, Codex's 32 KiB budget, `/import` |
| Configuration des beans Kafka | [docs/configurer-les-beans-kafka.md](docs/configurer-les-beans-kafka.md) - chapitre 30, les deux fabriques et la désérialisation JSON |
| Vocabulaire Kafka | [docs/vocabulaire-kafka.md](docs/vocabulaire-kafka.md) - aide-mémoire : topic, partition, événement, clé, groupe de consommateurs, et les topics du tandem Dispatch / Tracking |
| Comprendre `CompletableFuture` | [docs/comprendre-completablefuture.md](docs/comprendre-completablefuture.md) - le principe : un future est une boîte, `.get()` l'ouvre |
| Le facteur Kafka | [docs/comprendre-le-facteur-kafka.md](docs/comprendre-le-facteur-kafka.md) - comment un message arrive jusqu'à `listen(...)`, le message pourri, la démo de Dispatch #2 |
| Consumer groups | [docs/comprendre-les-consumer-groups.md](docs/comprendre-les-consumer-groups.md) - leçon 37 : partage ou copie, failover, rebalancing, la pause, et les pièges du quiz |
| Test d’intégration Kafka de Dispatch | [docs/comprendre-le-test-integration-kafka.md](docs/comprendre-le-test-integration-kafka.md) - H4 : le schéma, le code en 7 blocs, les 8 questions, les logs et les points à retenir |
| Test d’intégration Kafka de Dispatch — synthèse H4 | [docs/comprendre-le-test-integration-kafka-synthese.md](docs/comprendre-le-test-integration-kafka-synthese.md) - version courte avec le schéma, les repères IntelliJ et les points à retenir |
| Clés et ordre des messages | [docs/comprendre-les-cles-et-l-ordre.md](docs/comprendre-les-cles-et-l-ordre.md) - leçons 43 et 44 : même clé, même partition, même instance ; `KEY` ou `RECEIVED_KEY` ; le piège sans clé |
| Commandes Kafka | [docs/commandes-kafka.md](docs/commandes-kafka.md) - leçon 45 : les étapes de la démo, `kafka-topics`, `kafka-consumer-groups`, envoyer et relire avec une clé, outils Docker ou Windows depuis Git Bash |
| Tandem Dispatch / Tracking | [tandem-dispatch-tracking.md](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot-tracking-service/blob/notes/docs/tandem-dispatch-tracking.md) (dépôt tracking, branche `notes`) - quelles branches marchent ensemble, le flux des messages, le test de bout en bout |
