# Repository guide

Guidance for Claude Code and Codex when working on this repository. Codex reads this file
directly; Claude Code reads it through the `@AGENTS.md` import in `CLAUDE.md`.

## Project at a glance

Personal lab repository for John Thompson's Udemy course *Introduction to Kafka with Spring Boot*.
The course code comes from Lydtech Consulting (original repository: `lydtechconsulting/introduction-to-kafka-with-spring-boot`).
The application is `dispatch`, a message-driven service that consumes and produces Kafka messages.

**Tandem note:** which dispatch and tracking branches work together, how the messages flow, and how to run the
end-to-end test: [`docs/tandem-dispatch-tracking.md`](https://github.com/PierreSQS/jt-introduction-to-kafka-with-spring-boot-tracking-service/blob/notes/docs/tandem-dispatch-tracking.md)
(branch `notes` of the tracking service repository).

| Area | Reference |
|---|---|
| Runtime | Java 25, Spring Boot 4.2.0 (`spring-boot-starter-kafka`, `spring-boot-starter-kafka-test`) |
| Build | Maven wrapper 3.3.4 (`only-script`), Maven 3.10.2 |
| Libraries | Lombok, declared as annotation processor |
| Root package | `dev.lydtech.dispatch` |
| Entry point | `DispatchApplication` |

The repository is an old clone (course branches up to Spring Boot 3.5) being moved to Spring Boot 4.2.0,
starting with branch `01-initial-sb420`. Older branches (`-sb313` ... `-sb354`) still target Java 17/21.

**Open work** is tracked in the GitHub issues of `PierreSQS/jt-introduction-to-kafka-with-spring-boot`
(`gh issue list`): include the open ones in any status report.

## Build and test

Use JDK 25 (`JAVA_HOME`) and the wrapper. Commands below are for Git Bash; use `mvnw.cmd` in cmd/PowerShell.

**Shell:** run commands through Git Bash as a login shell (`bash -lc "<command>"`): JDK 25 comes from `~/.bashrc`.
Do not use `--noprofile` / `--norc`, and do not rely on PowerShell, whose `JAVA_HOME` points to an older JDK.

| Task | Command |
|---|---|
| Full build (compile, tests, jar) | `./mvnw clean verify` |
| Unit tests only | `./mvnw test` |
| One test class | `./mvnw test -Dtest=DispatchApplicationTests` |
| One test method | `./mvnw test -Dtest=DispatchApplicationTests#contextLoads` |
| Run the application | `./mvnw spring-boot:run` |

No linter or formatter is configured.

**CI:** GitHub Actions runs `.github/workflows/build.yml` on pushes to `*-sb420` branches that contain the workflow, except pushes that only change Markdown files or `LICENSE`, or by hand with **Run workflow** in the Actions tab.
It runs `./mvnw --batch-mode clean verify` with Java 25. On success, the `dispatch` JAR is available as
the `dispatch-jar` artifact on the workflow run page.

**IntelliJ:** the project SDK lives in the git-ignored `.idea/` and is not updated by the pom. If a build is red in
IntelliJ but green with `./mvnw`, check that the project SDK is Java 25.

## Build configuration to preserve

- `maven-compiler-plugin` declares Lombok in `annotationProcessorPaths` in both `default-compile` and
  `default-testCompile`. Keep the two executions identical: when they differ, IntelliJ splits main and test
  into two modules.

## Testing

- **Always use AssertJ `assertThat`**, never JUnit's `assertEquals` / `assertTrue` / `assertThrows`.
- Assert exceptions with `assertThatThrownBy(...)` (or `assertThatExceptionOfType(...)`), **including the message**
  when the exception carries one, not only the type.
- Surefire runs `*Test` / `*Tests` during `test`. Failsafe (`*IT`, during `verify`) is **not configured yet**:
  an `*IT` class would not run until the plugin is added to the pom.
- Boot 4 no longer initializes Mockito `@Captor` fields: a test class using captors also needs
  `@ExtendWith(MockitoExtension.class)`.
- Boot 4 splits its test support into modules, so test annotations live in new packages: let the IDE resolve
  the imports rather than guessing them.
- A test that needs Docker (e.g. Testcontainers) must **fail** when Docker is missing, never be skipped.

## Branches

- One branch per lecture, named after the course branch plus the Spring Boot version: `<index>-<name>-sbNNN`
  (e.g. `01-initial-sb420`). The leading number is the course's branch index, **not** the Udemy chapter number.
- Each lesson branch starts from the tip of the previous one. Branches are never merged into `main`; no pull requests.
- `-jt-` in a name = restarted from the original course branch; `-bkup` = local safety copy, never pushed;
  `-revisit` = copy to redo or experiment.
- The original course branches are mirrored on `origin` without suffix (`origin/01-initial`, `origin/02-consume`, ...).
- Branch `notes` is an orphan branch holding notes only, never code. It is opened in the worktree
  `../_worktrees/kafka-with-spring-boot-notes`; every worktree goes under `../_worktrees/`.

## Issues

Every issue starts with this header, so that the course can be replayed branch by branch:

```
**Branch:** `<branch where the work is done>`
**Applies from:** SecNN_ChapNN or SecNN_AssnNN (<why: the first lecture where the concerned code exists>)

## Why

**<one or two sentences: first what we want, then what is wrong today; facts written out>**
```

- Then the body, with smaller headings (`###`) so that the Why stays the most visible: first the **context**
  (what the code does, what the test checks), only then the technical details, as lists, tables or a small diagram.
  Finish with a **Done when** checklist.
- Be precise: name the send, the method and the topic (`producerMock.send(...)` to the topic `dispatch.tracking`),
  and keep messages (`OrderDispatched`) and topics (`order.dispatched`) apart.
- Model issues: #8 and #9.
- Labels: `prio: …`, `effort: …`, plus a type label.
- **Hard-core tickets** (labels `hard-core` + `training`, title `Hard core HN: …`) are numbered H1, H2, … **across
  both repositories**. Before naming one, list the `hard-core` issues of both repositories (open and closed) and
  take the next number.
- Before creating an issue, search the open **and** closed ones: if one already covers the topic, say so and
  propose to complete it.

## Commits

Every commit starts with the Udemy lecture instead of `feat:`/`chore:`:

| Prefix | When |
|---|---|
| `Sec05_Chap25:` | what the lecture itself asks for |
| `Sec05_Chap25-X:` | our own additions: upgrades, cleanups, docs, tooling |
| `SecNN_AssnNN:` | assignment lectures |
| `...-NOK:` | tests knowingly red, or a known bug with green tests |

The section and chapter come from the Udemy course list, which may renumber lectures: confirm them with the
user before committing.

- **Subject**: why the commit exists, in a few plain words, not the list of changes.
- **Body**: optional, 2-3 lines at most. Longer explanations go into a GitHub commit comment.
- **Trailer**: when an assistant runs the commit, include a `Co-authored-by: <assistant>` trailer by default,
  naming the assistant that committed. If the user asks to omit it, honor that request without asking for a reason.
- **Java header**: every Java file created or changed has one ` * Modified by Pierrot on DD-MM-YYYY` line (today's date)
  in its class Javadoc: update the date if the line exists, otherwise add it (create the Javadoc if needed).
  A `Created by` line stays as it is: the `Modified by` line goes below it.
