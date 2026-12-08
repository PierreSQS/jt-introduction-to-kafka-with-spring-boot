# Travailler avec Claude Code

Ce que j'apprends sur Claude Code en l'utilisant dans ce dépôt.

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
