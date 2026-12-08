# Travailler avec Claude Code

Ce que j'apprends sur Claude Code en l'utilisant dans ce dépôt.

## Qui lit quoi : `AGENTS.md`, `CLAUDE.md`, `.claude/rules/`

**À retenir : Codex ne lit pas `.claude/rules/`. Une règle que les deux assistants doivent suivre va dans `AGENTS.md`.**

| Fichier | Claude Code | Codex |
|---|---|---|
| `AGENTS.md` | oui, via la ligne `@AGENTS.md` de `CLAUDE.md` | oui, directement |
| `CLAUDE.md` | oui, à chaque session | non |
| `.claude/rules/*.md` | oui, tout seul : au début de la session, ou dès qu'il ouvre un fichier qui correspond au `paths:` de la règle | non, sauf si `AGENTS.md` lui dit de lire ce fichier |

Exemple dans `spring-7-rest-mvc` : `.claude/rules/testing.md` a un `paths: src/test/**`.
Claude Code le charge dès qu'il touche un test. Codex ne le lit que parce que la section 4 de `AGENTS.md`
lui dit « avant de répondre sur ce sujet, lis ce fichier ».

## La taille de `AGENTS.md` chez Codex

**À retenir : Codex lit au plus 32 Kio d'`AGENTS.md` au démarrage, et ce budget est partagé entre tous les `AGENTS.md` du projet.**

Vérifié le 08-12-2026 dans le code source de Codex (`openai/codex`, `codex-rs/core/src/agents_md.rs`) :

```rust
let mut remaining = config.project_doc_max_bytes;          // budget de départ : 32768 octets
...
remaining = remaining.saturating_sub(entry.contents.len()); // chaque fichier lu est retiré du budget
```

- Budget épuisé : Codex saute les fichiers suivants, avec un avertissement.
- Le budget se change dans `~/.codex/config.toml` : `project_doc_max_bytes = 65536`.
- Deux pages de la doc se contredisaient (« combined size » contre « each file ») : c'est le code qui a tranché.
- Pas vérifié : si l'`AGENTS.md` global (`~/.codex`) entame aussi ce budget.

| Fichier | Taille (08-12-2026) |
|---|---|
| `AGENTS.md` de ce dépôt | 3,4 Ko |
| `AGENTS.md` de `spring-7-rest-mvc` | 9,5 Ko |

### Découper un jour `AGENTS.md`

Codex n'a pas d'import comme le `@fichier` de Claude Code. Deux façons :

| Façon | Comment | Problème |
|---|---|---|
| A. `AGENTS.md` dans des sous-dossiers | Codex les lit de la racine jusqu'au dossier où il est lancé | Lancé depuis la racine, il ne les voit pas ; et ils partagent le même budget |
| B. Fichiers par sujet + un renvoi dans `AGENTS.md` (« avant de toucher un test, lis `…/testing.md` ») | Codex les lit à la demande | Chaque fichier dépend d'une phrase de renvoi qu'il ne faut pas oublier |

**Décision : pas de découpage tant que `AGENTS.md` reste petit. Vers 15 Ko, on découpe avec la façon B.**

## `/import` : reprendre les outils de Codex

**À retenir : `/import` devient utile le jour où je vois chez Codex un outil qui me manque dans Claude Code.**
Pas avant : chacun garde ses propres outils, et tout fonctionne déjà.

### Ce que ça fait

Codex et Claude Code ont chacun leurs réglages sur mon PC :

| Assistant | Réglages |
|---|---|
| Codex | `~/.codex/config.toml` |
| Claude Code | `~/.claude/` |

`/import` lit les réglages de Codex et liste ce qu'il peut **copier** dans Claude Code :
serveurs MCP (outils branchés, comme Postman ou Chrome), commandes, skills, instructions.

```text
/import                  # affiche la liste, ne change rien
/import --yes=<digest>   # applique la copie ; le digest est donné par la liste
```

Si `/import` n'existe pas dans la session, la même chose en terminal : `claude import`.

### Ce que ça ne fait pas

`/import` ne relie pas Codex à un dépôt. Pour que Codex et Claude Code lisent les mêmes règles
dans un dépôt, c'est `AGENTS.md` (lu par Codex) importé par `CLAUDE.md` (une ligne : `@AGENTS.md`).

### D'où ça vient

`/init` l'a proposé le 08-12-2026 en créant le `CLAUDE.md` de la branche `01-initial-sb420`,
parce qu'il avait trouvé une config Codex sur mon PC.
