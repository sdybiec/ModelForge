<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/logo/modelforge-mark-dark.svg">
  <img src="docs/logo/modelforge-mark.svg" alt="ModelForge logo" width="96" height="96">
</picture>

# ModelForge

[![CI](https://github.com/sdybiec/ModelForge/actions/workflows/ci.yml/badge.svg)](https://github.com/sdybiec/ModelForge/actions/workflows/ci.yml)

**Forge EMF model, edit, editor and tests code from your Ecore, in a plain Maven build.**

ModelForge runs the Eclipse EMF code generator from a `.genmodel` with **no Eclipse, Tycho or p2 runtime**. It
merges with **JMerge**, so `@generated NOT` hand edits survive regeneration. It packages the common `exec:java`
plus hand-written generator pattern as a proper, reusable Maven plugin: one `<plugin>` entry, the codegen
dependencies carried **inside** the plugin (your project needs none of them), a lifecycle binding, a staleness
check, and class-loader isolation.

```xml
<plugin>
  <groupId>com.humanfactor.modelforge</groupId>
  <artifactId>modelforge-maven-plugin</artifactId>
  <version>1.0.3</version>
  <executions>
    <execution>
      <goals><goal>generate</goal></goals>
      <configuration>
        <genmodel>${project.basedir}/model/MyModel.genmodel</genmodel>
      </configuration>
    </execution>
  </executions>
</plugin>
```

Goals: **`modelforge:generate`** (bound to `generate-sources` by default) and **`modelforge:generate-all`**.

The plugin carries the generator, but the **generated code** compiles against the EMF runtime, which your
project declares: `org.eclipse.emf.ecore` and `org.eclipse.emf.common`, plus `org.eclipse.emf.ecore.xmi` when the
genmodel's resource type is XMI or XML (its generated `*ResourceImpl` extends `XMIResourceImpl`). In the 2.43.0
train those are `ecore 2.40.0`, `common 2.43.0` and `ecore.xmi 2.39.0`, all on Maven Central.

## Why

The official EMF code generator ships as an Eclipse, Ant or Tycho citizen. There is no lightweight Maven plugin
for non-Tycho projects, which is why the `exec:java` pattern is common. ModelForge does it properly and
reproducibly.

## Installation

ModelForge publishes two artifacts to this repository's **GitHub Packages** Maven registry, at the same version:

| Artifact | What it is | Add it as |
|----------|------------|-----------|
| `com.humanfactor.modelforge:modelforge-maven-plugin` | the Maven goals | a `<plugin>` |
| `com.humanfactor.modelforge:modelforge-core` | the generation engine as a plain library jar | a `<dependency>` |

GitHub Packages needs a token even to read, so first, for either one:

1. In `~/.m2/settings.xml`, add a server with a GitHub personal access token that has the `read:packages` scope
   (in CI, the workflow's `GITHUB_TOKEN` works):

   ```xml
   <servers>
     <server>
       <id>github-modelforge</id>
       <username>YOUR_GITHUB_LOGIN</username>
       <password>${env.GITHUB_TOKEN}</password>
     </server>
   </servers>
   ```

Then, in your `pom.xml`, add the registry for what you use. Maven reads plugins and dependencies from separate
repository lists, so the plugin needs a `<pluginRepository>` and `modelforge-core` a `<repository>`. Either way the
`<id>` must match the server's.

2. **The plugin:** add the registry as a plugin repository, then the `<plugin>` entry at the top of this README:

   ```xml
   <pluginRepositories>
     <pluginRepository>
       <id>github-modelforge</id>
       <url>https://maven.pkg.github.com/sdybiec/ModelForge</url>
     </pluginRepository>
   </pluginRepositories>
   ```

   To call goals by prefix from the command line (`mvn modelforge:generate-all`) rather than by full coordinates,
   also add `<pluginGroups><pluginGroup>com.humanfactor.modelforge</pluginGroup></pluginGroups>` to `settings.xml`.

3. **`modelforge-core`:** add the registry as a repository, then the dependency:

   ```xml
   <repositories>
     <repository>
       <id>github-modelforge</id>
       <url>https://maven.pkg.github.com/sdybiec/ModelForge</url>
     </repository>
   </repositories>

   <dependencies>
     <dependency>
       <groupId>com.humanfactor.modelforge</groupId>
       <artifactId>modelforge-core</artifactId>
       <version>1.0.3</version>
     </dependency>
   </dependencies>
   ```

   Its POM names `modelforge-parent`, which Maven fetches from the same repository. See
   *Using the engine as a library* for the API.

Both bring in the EMF runtime, which resolves from Maven Central.

**Without Maven.** Each [GitHub release](https://github.com/sdybiec/ModelForge/releases) has
`modelforge-core-X.Y.Z.jar` and `modelforge-maven-plugin-X.Y.Z.jar` attached, with their sources jars, so they can be
downloaded without a token. The core jar holds only ModelForge's own classes: put the EMF 2.43.0 train beside it on
the class path (`org.eclipse.emf.codegen.ecore 2.43.0` and what it depends on; see *EMF baseline*).

## Goal & parameters — `modelforge:generate`

| Parameter | Property | Default | Notes |
|-----------|----------|---------|-------|
| `genmodel` | `emf.genmodel` | — (required) | the `.genmodel` to generate from |
| `projectTypes` | `emf.projectTypes` | `MODEL` | any of `MODEL`, `EDIT`, `EDITOR`, `TESTS` |
| `outputDirectory` | `emf.outputDirectory` | `${project.build.directory}/generated-sources/emf` | where `MODEL` sources are written |
| `editOutputDirectory` | `emf.editOutputDirectory` | `…/generated-sources/emf-edit` | where `EDIT` sources are written |
| `editorOutputDirectory` | `emf.editorOutputDirectory` | `…/generated-sources/emf-editor` | where `EDITOR` sources are written |
| `testsOutputDirectory` | `emf.testsOutputDirectory` | `…/generated-sources/emf-tests` | where `TESTS` sources are written |
| `forceOverwrite` | `emf.forceOverwrite` | `true` | make a **read-only** generated file writable and write it (EMF's `forceOverwrite`); when `false`, such a file is left as it was, its new content goes beside it as `.<name>.new`, and the plugin warns. Overrides the genmodel's own `forceOverwrite`. |
| `uriMappings` | — | — | extra `sourceURI → targetURI` entries for the global URI map (e.g. to resolve `platform:/plugin/...` references), each a `<property>` with `<name>` and `<value>`; see *Usage* |
| `addCompileSourceRoot` | `emf.addCompileSourceRoot` | `true` | register each requested output directory as a compile source root |
| `checkStaleness` | `emf.checkStaleness` | `true` | skip when every requested output is newer than the genmodel (+ sibling `.ecore`) |
| `verbose` | `emf.verbose` | `false` | compact (default) logs the generated-file **count**; verbose lists **each** generated file. The list is always emitted at `-X` debug level. |
| `isolatedClassLoader` | `emf.isolatedClassLoader` | `true` | run in a dedicated class loader |
| `generatorAdapterFactories` | — | — (EMF's) | `GeneratorAdapterFactory` class names to generate through **in place of** EMF's `GenModelGeneratorAdapterFactory`; see *Custom templates* below |
| `generatorClasspath` | — | — | jars or class directories the factories load from, besides the plugin's dependencies |
| `ignoreDynamicTemplates` | `emf.ignoreDynamicTemplates` | `false` | generate from precompiled templates even when the genmodel sets `dynamicTemplates`, whose templates the plugin otherwise compiles; see *Dynamic templates* below |
| `skip` | `emf.skip` | `false` | skip entirely |

The user properties keep their `emf.` prefix: they name EMF settings, and it keeps a migration from the plugin
ModelForge grew out of to a change of coordinates (see *Migrating*).

## Goal — `modelforge:generate-all`

Generates EMF model code for **every** `.genmodel` under a directory, for a project that keeps several, such as
a versioned model with one genmodel per version in its own version-suffixed package. Each genmodel is generated
in its own fresh, isolated class loader, so their process-global EMF statics never cross-talk, and since each
declares its own package they all generate into distinct sub-packages of one `outputDirectory`.

```bash
mvn com.humanfactor.modelforge:modelforge-maven-plugin:generate-all \
    -Demf.modelDirectory=src/main/resources/model -Demf.outputDirectory=src/main/java
```

It is not bound to a phase by default (run it when the models change); bind it to `generate-sources` to run it on
every build. It takes `modelDirectory` (default `src/main/resources/model`), `outputDirectory` (default
`${project.build.sourceDirectory}`), `forceOverwrite`, `addCompileSourceRoot`, `generatorAdapterFactories` and
`generatorClasspath`.

## Usage

Generate into `target/generated-sources` and compile it as part of the build: the snippet at the top.

Resolving a `platform:/plugin/...` reference the genmodel depends on:

```xml
<configuration>
  <genmodel>${project.basedir}/model/MyModel.genmodel</genmodel>
  <uriMappings>
    <property>
      <name>platform:/plugin/some.other.model/</name>
      <value>${project.baseUri}../other/</value>
    </property>
  </uriMappings>
</configuration>
```

- **Each mapping is a `<property>`**, with the source URI as its `<name>` and the target as its `<value>`. A URI
  cannot be an XML element name, so the `<source>target</source>` form a `Map` parameter would take is not
  available.
- **A source ending in `/` maps every URI under it**, so one entry covers a whole plug-in: here,
  `platform:/plugin/some.other.model/model/Other.genmodel` and its `.ecore` alike.
- **Write the target as a URI.** `${project.baseUri}` is the project directory as a `file:` URI, ending in `/`. A
  bare path works on Unix but not on Windows, where `C:` reads as a URI scheme.

Adopting generated code into `src/main/java` (so `@generated NOT` customisations live under version control)
rather than compiling from the output directory: set `addCompileSourceRoot=false` and point `outputDirectory` at
the source tree; JMerge then merges each regeneration into your edited files.

### Per-type output (split-module layout)

Each requested project type is routed to its **own** directory (`MODEL`→`outputDirectory`,
`EDIT`→`editOutputDirectory`, etc.), so you can generate the model, edit, editor, and tests code into separate
locations from one invocation, or, more commonly, run the plugin once per module with a single `projectTypes`
value and that module's output directory:

```xml
<configuration>
  <genmodel>${project.basedir}/../model/model/MyModel.genmodel</genmodel>
  <projectTypes>
    <projectType>EDIT</projectType>
  </projectTypes>
  <editOutputDirectory>${project.build.directory}/generated-sources/emf</editOutputDirectory>
</configuration>
```

(`outputDirectory` always feeds `MODEL`; per-type overrides only apply to the types you actually request.)
Generated `EDIT` code compiles against `org.eclipse.emf.edit` (and `org.eclipse.emf.ecore.edit`), which the
consuming module declares; both are on Maven Central in the 2.43.0 train (2.23.0 and 2.15.0).

## Design

| Piece | Role |
|-------|------|
| `GenerationEngine` | In `modelforge-core`. Plain library (no Maven/Eclipse API): loads the genmodel, URI-maps `platform:/plugin/org.eclipse.emf.ecore/model/Ecore.genmodel` (and `Ecore.ecore`) to the copies inside the ecore jar, routes the genmodel's output directories to the configured ones, registers the `GenModelGeneratorAdapterFactory`, and generates the requested project types. Snapshots/restores the global `URIConverter.URI_MAP` keys it adds, and throws on any ERROR diagnostic. |
| `GenerateMojo` / `GenerateAllMojo` | Bind to `generate-sources`, (optionally) register the output as a compile source root, do a staleness check, refresh the `BuildContext` (m2e), and, by default, run the engine in a **fresh, isolated class loader**. |
| `IsolatedGeneration` | In `modelforge-core`. Runs `GenerationEngine.run` in a fresh class loader over a given `URLClassLoader`'s jars. |
| `GenerationException` | In `modelforge-core`. Checked failure carrying the underlying diagnostic/cause. |

### Class-loader isolation (the subtle part)

The EMF generator mutates process-global statics (`URIConverter.URI_MAP`, the package registries, the JMerge
facade). In a shared build JVM (multi-module reactors, `-T` parallel builds, the Maven daemon) those can leak
between executions. With `isolatedClassLoader=true` (default) the mojo reloads EMF and the engine from the
plugin's own jars under a **JDK-only parent**, invokes `GenerationEngine.run` reflectively (config crosses the
boundary as JDK types only, so there is no cast conflict), and discards the loader afterwards. If the plugin
loader is not a `URLClassLoader`, it falls back to in-process generation with a warning. Set
`isolatedClassLoader=false` only to debug.

### Staleness check

With `checkStaleness=true` (default) generation is skipped when every requested output directory holds `.java`
files and the oldest of them (across all directories) is newer than the genmodel **and** its sibling `.ecore`. A
missing or empty requested directory counts as stale, so adding a project type triggers a regeneration. Delete an
output (or touch the genmodel/ecore) to force one.

## IDE integration (m2e)

The plugin ships an embedded m2e lifecycle mapping (`META-INF/m2e/lifecycle-mapping-metadata.xml` inside the
plugin jar), so Eclipse users get a **frictionless mapping with no workspace configuration**: the `generate` goal
is executed by m2e rather than flagged *"Plugin execution not covered by lifecycle configuration"*. It maps
`generate` to `<execute>` with `runOnConfiguration=true` (runs on project import / configuration update, so the
generated sources exist and the added compile source root resolves) and `runOnIncremental=true` (regenerates on
incremental builds; the staleness check skips when the genmodel and sibling `.ecore` are unchanged, and the mojo
refreshes the `BuildContext` as m2e requires). No `<pluginManagement>` / `lifecycle-mapping` boilerplate is needed
in consuming POMs.

## Dynamic templates (`dynamicTemplates`, `templateDirectory`)

A genmodel with `dynamicTemplates="true"` generates from its `templateDirectory` first and EMF's own templates
after, so the directory can hold whole templates or only the include files EMF's templates look for. Inside
Eclipse, EMF compiles those templates as it generates. Outside one it compiles none: `JETEmitter` compiles only
when `EMFPlugin.IS_ECLIPSE_RUNNING`, and the precompiled classes are skipped too, so every template would generate
an empty string, and in place JMerge would empty the existing files of every `@generated` member. (Measured on EMF
2.43: a 59,448-byte generated editor came back as 5,825 bytes, with a successful build.)

So **ModelForge compiles them itself**, the way Eclipse does, and `templateDirectory` means in the build what it
means in the IDE:

- each adapter's own template path is used, with `JETCompiler`, and the Java is compiled with the JDK's compiler,
  or with ECJ (which the plugin carries) when Maven runs on a JRE;
- a compiled class keeps its template's package and class, with `_` appended as EMF does in the IDE (`Editor`
  becomes `Editor_`), so that it does not collide with EMF's precompiled class of that name;
- icons (`edit/Item.gif`, …) and merge rules (`emf-merge.xml`) are taken from the template directory too, as in
  the IDE;
- everything is compiled **before anything is written**. A template that does not compile fails the run, naming
  the template and the compiler's message, and leaves the output as it was.

With no `templateDirectory`, the compiled templates are EMF's own, and they generate byte-identical output to the
precompiled classes, fresh and in place, for all four project types. Compiling costs a few seconds per genmodel.

**Map the template directory.** A `templateDirectory` such as `/my.project/templates` is a workspace path, and
outside Eclipse there is no workspace. Map its project with `uriMappings`, both URIs ending in `/`:

```xml
<uriMappings>
  <property>
    <name>platform:/resource/my.project/</name>
    <value>file:${project.basedir}/</value>
  </property>
</uriMappings>
```

An unmapped template directory is refused before anything is written. EMF would otherwise fall through to its own
templates without a word.

Where the genmodel keeps `dynamicTemplates` for the IDE and the build should use the precompiled templates
instead, set `ignoreDynamicTemplates` (`-Demf.ignoreDynamicTemplates=true`): the attribute is turned off on the
loaded genmodel, with a warning, and the genmodel file is not changed.

And a run that writes any **empty** file fails, naming it. That catches a precompiled template class that could
not be loaded, since EMF's adapters skip a missing class quietly and the template then generates nothing.

## Custom templates, headless (`generatorAdapterFactories`)

The other route is the one EMF's generator already exposes: precompile the templates (EMF's `JETCompiler`), and
write a generator adapter factory whose adapters name those classes in `getJETEmitterDescriptors()`. It suits
templates that ship as a library rather than as a project directory, and it needs no compiler at generation time.
`generatorAdapterFactories` tells the plugin to generate through that factory instead of EMF's:

```xml
<execution>
  <!-- process-classes, so that the factory this project compiles exists -->
  <phase>process-classes</phase>
  <goals><goal>generate</goal></goals>
  <configuration>
    <genmodel>${project.basedir}/model/MyModel.genmodel</genmodel>
    <projectTypes>EDITOR</projectTypes>
    <generatorAdapterFactories>
      <factory>com.example.codegen.MyGeneratorAdapterFactory</factory>
    </generatorAdapterFactories>
    <generatorClasspath>
      <element>${project.build.outputDirectory}</element>
    </generatorClasspath>
  </configuration>
</execution>
```

- **In place of, not beside.** Two factories registered for the GenModel package would each generate every file.
  A factory that only changes some templates should extend `GenModelGeneratorAdapterFactory` and override the
  adapters it changes. To run an additional factory beside EMF's, list
  `org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory` too.
- **How a factory is created.** From a `public static GeneratorAdapterFactory.Descriptor DESCRIPTOR` the class
  declares itself, otherwise from its public no-argument constructor. A `DESCRIPTOR` inherited from EMF's factory
  does not count, since it would create EMF's factory and not the one named.
- **Where it is loaded from.** The plugin's own dependencies (declare the factory's jar under the plugin's
  `<dependencies>`), or `generatorClasspath`, through a class loader whose parent holds the plugin's EMF. Either
  way the factory must not bring its own copy of EMF codegen, or it is not a `GeneratorAdapterFactory` as the
  plugin sees it. The plugin refuses that case, a class it cannot load, and a `generatorClasspath` element that
  does not exist, each naming the remedy.

`generate-all` takes the same two parameters.

## EMF baseline

ModelForge 1.0 generates with the **EMF 2.43.0 release train** (Eclipse 2025-09 / 4.37), all from Maven Central:
`codegen.ecore 2.43.0`, `codegen 2.27.0`, `common 2.43.0`, `ecore 2.40.0`, `ecore.xmi 2.39.0`. The train is carried
inside the plugin, so consuming projects add none of it to their classpath.

The **Eclipse platform underneath it is pinned in full**, so the generator's runtime is the same on every build:
`core.runtime 3.34.0`, `core.resources 3.22.0` and every other platform, JDT, OSGi and JNA artifact codegen pulls
in. EMF's POMs declare the platform bundles as open ranges (`core.runtime [3.9.0,4.0.0)`, `jdt.core
[3.26.0,4.0.0)`, …), which unpinned float to the newest compatible release on every resolve. The pins live in
`modelforge-parent` and apply to your build too, since Maven reads them when it resolves the plugin.

To generate with a different EMF, bump the `emf.*` properties in `pom.xml` **together** (an older `common` with
a newer `codegen` fails with `NoSuchMethodError: CommonUtil.newURL(String)`), then re-pin the platform; see
[RELEASING.md](RELEASING.md#bump-emf).

## Migrating from `emf-codegen-maven-plugin`

ModelForge is the code generator previously shipped inside [Cambium](https://github.com/sdybiec/EMF-Model-Evolution)
as `com.humanfactor.emf:emf-codegen-maven-plugin`. Migrating is a change of coordinates and prefix:

| | Before | ModelForge |
|---|---|---|
| groupId | `com.humanfactor.emf` | `com.humanfactor.modelforge` |
| artifactId | `emf-codegen-maven-plugin` | `modelforge-maven-plugin` |
| goal prefix | `emf-codegen:generate` | `modelforge:generate` |
| registry | `maven.pkg.github.com/sdybiec/EMF-Model-Evolution` | `maven.pkg.github.com/sdybiec/ModelForge` |

Goals, parameters and `emf.*` user properties are unchanged. ModelForge 1.0.0 also includes the fixes made after
`emf-codegen-maven-plugin` 4.2.x was published; see [CHANGELOG.md](CHANGELOG.md).

## Known limitations / future hardening

- **`fork`**: an out-of-process mode (separate JVM) would fully sidestep the static-state problem for extreme
  cases; the isolated class loader covers the common ones. Not yet implemented.

## Using the engine as a library (`modelforge-core`)

The engine the plugin runs is published on its own as a plain jar, `com.humanfactor.modelforge:modelforge-core`,
with the EMF codegen runtime as its dependencies and no Maven API. Use it to generate from a program, a test, or
another build tool:

```xml
<dependency>
  <groupId>com.humanfactor.modelforge</groupId>
  <artifactId>modelforge-core</artifactId>
  <version>1.0.3</version>
</dependency>
```

```java
Map<String, String> outputs = Map.of(GenerationEngine.MODEL, "target/generated-sources/emf");
List<String> written = GenerationEngine.run("model/MyModel.genmodel", outputs, true, null);
```

`GenerationEngine.run` mutates EMF's process-global statics, as the generator always does. To keep them out of a
long-lived JVM, call `IsolatedGeneration.run` with a `URLClassLoader` whose jars hold `modelforge-core` and EMF:
it runs the engine in a fresh loader and discards it afterwards.

To add it to a build, see *Installation*, step 3.

## Building

JDK 17+ and Maven 3.6.3+: `mvn verify`. The build has two modules under the `modelforge-parent` pom:
`modelforge-core` (the engine, with the tests and fixtures) and `modelforge-maven-plugin` (the goals). Each
produces a jar and a sources jar in its `target/`. Releasing is described in [RELEASING.md](RELEASING.md).

## License

[Eclipse Public License 2.0](LICENSE). ModelForge runs the Eclipse EMF code generator; Eclipse and EMF are
trademarks of the Eclipse Foundation, and ModelForge is not affiliated with or endorsed by it.
