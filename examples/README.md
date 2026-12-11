# Examples

Four small projects, one per common setup, all generating from the same Library model (libraries, writers and
books). Each is a standalone Maven project with a test that checks what the docs say it does, and CI builds them
all against the plugin from the same commit, so the configuration the docs show is configuration that works.

| Example | Shows | Its test checks |
|---|---|---|
| [`library-basic`](library-basic/) | `generate` into `target/generated-sources`, compiled with the project | the generated API works: a library built, saved as XMI and loaded back |
| [`library-checked-in`](library-checked-in/) | generated code committed in `src/main/java`, with a hand edit marked `@generated NOT` | the hand edit survives: CI regenerates in place, runs the test, and checks that `src/main/java` is unchanged |
| [`library-custom-type`](library-custom-type/) | a project type its own generator adapter factory adds, generated with `customProjectTypes` into `target/report` | the factory's report on the model was written where `customProjectTypes` sends it |
| [`library-split`](library-split/) | one genmodel, a `library-model` module (`MODEL`) and a `library-edit` module (`EDIT`) | the generated item providers label a book, reading the generated `plugin.properties` |
| [`library-versions`](library-versions/) | `generate-all` over two versions of the model, each in its own package | both versions are generated side by side, and only version 2 has the new attribute |

## Build one

ModelForge and EMF both come from Maven Central, so each example builds on its own with JDK 17 and Maven. In the
example's directory:

```bash
mvn verify
```

## Build them all against your working copy

From the repository root, install the plugin you are working on, then build the examples with it:

```bash
mvn install -DskipTests
version=$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)
mvn -f examples/pom.xml verify -Dmodelforge.version="$version" -Demf.checkStaleness=false
```

`-Dmodelforge.version` overrides the released version the examples name with the one you just installed.
`-Demf.checkStaleness=false` makes `library-checked-in` regenerate in place even though its code is newer than its
model, which is what proves its hand edit survives.

## The docs take their code from here

Docs pages show sections of these files, marked in them with `docs:start <name>` and `docs:end <name>`. The docs
build checks every such block against the example, so a page cannot drift from code that builds.
