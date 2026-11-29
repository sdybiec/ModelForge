<div class="mf-hero" markdown>
<img class="mf-only-light" src="logo/modelforge-mark.svg" alt="ModelForge logo">
<img class="mf-only-dark" src="logo/modelforge-mark-dark.svg" alt="ModelForge logo">
<div>
<h1>Model<span class="mf-forge">Forge</span></h1>
<p><strong>Forge EMF model, edit, editor and tests code from your Ecore, in a plain Maven build.</strong></p>
<p class="mf-badges"><a href="https://github.com/sdybiec/ModelForge/actions/workflows/ci.yml"><img src="https://github.com/sdybiec/ModelForge/actions/workflows/ci.yml/badge.svg" alt="CI status"></a></p>
</div>
</div>

ModelForge runs the Eclipse EMF code generator from a `.genmodel` with **no Eclipse, Tycho or p2 runtime**. It
merges with **JMerge**, so your `@generated NOT` hand edits survive regeneration, and it is one `<plugin>` entry:
the generator and everything it needs travel **inside** the plugin, so your project adds none of it.

```xml
<plugin>
  <groupId>com.humanfactor.modelforge</groupId>
  <artifactId>modelforge-maven-plugin</artifactId>
  <version>1.0.4</version>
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

Then `mvn compile`: the model code is generated into `target/generated-sources/emf` and compiled with the rest of
your sources. [Install it](getting-started/installation.md), then take
[your first generation](getting-started/first-generation.md) step by step.

<div class="mf-cast" data-cast="assets/casts/generation-run.cast">
<a href="https://sdybiec.github.io/ModelForge/getting-started/first-generation/#see-it-run">▶ Watch a generation
run</a>: a terminal recording of ModelForge generating and compiling a model's code (plays on the docs site).
</div>

```mermaid
flowchart LR
  G[".genmodel<br/>+ .ecore"] --> M["mvn compile"]
  subgraph build ["your Maven build"]
    M --> F["ModelForge<br/>modelforge:generate"]
    F --> J["generated Java<br/>merged with your<br/>@generated NOT edits"]
    J --> C["compiled with<br/>your sources"]
  end
```

## What do you want to do?

<div class="grid cards" markdown>

-   :material-rocket-launch-outline:{ .lg .middle } **Generate model code in my build**

    ---

    Add the plugin, point it at your `.genmodel`, and compile the generated code with the rest.

    [:octicons-arrow-right-24: Your first generation](getting-started/first-generation.md)

-   :material-source-branch:{ .lg .middle } **Keep hand edits in version control**

    ---

    Generate into `src/main/java` and let JMerge carry your `@generated NOT` changes across regenerations.

    [:octicons-arrow-right-24: Generated sources or checked-in code](use-cases/where-generated-code-lives.md)

-   :material-view-split-vertical:{ .lg .middle } **Split model, edit and editor code**

    ---

    One genmodel, one module per project type, each generating only its own code.

    [:octicons-arrow-right-24: Split modules](use-cases/split-modules.md)

-   :material-layers-triple-outline:{ .lg .middle } **Generate many genmodels**

    ---

    Every `.genmodel` under a directory, each in its own isolated run: say, one per model version.

    [:octicons-arrow-right-24: Several genmodels](use-cases/several-genmodels.md)

-   :material-file-code-outline:{ .lg .middle } **Change what gets generated**

    ---

    Your own JET templates, compiled in the build as Eclipse does, or a generator of your own.

    [:octicons-arrow-right-24: Templates](use-cases/dynamic-templates.md) ·
    [Generators](use-cases/custom-generators.md)

-   :material-swap-horizontal:{ .lg .middle } **Move off Eclipse-only generation**

    ---

    From the IDE's *Generate Model Code*, a Tycho build, or `emf-codegen-maven-plugin`.

    [:octicons-arrow-right-24: Migrating](use-cases/migrating.md)

</div>

Not sure which setup fits? [Use cases](use-cases/index.md) starts with a decision tree.

## Why ModelForge

The EMF code generator ships as an Eclipse, Ant or Tycho citizen, with no lightweight Maven plugin for projects
that do not build with Tycho. So the common workaround is `exec:java` and a hand-written launcher. ModelForge
packages that properly:

| | Eclipse *Generate Model Code* | Tycho build | `exec:java` + your launcher | **ModelForge** |
|---|---|---|---|---|
| Runs in a plain Maven build | :material-close: IDE only | :material-close: needs Tycho and p2 | :material-check: | :material-check: |
| Generator setup in your POM | n/a | target platform | the codegen dependencies and your launcher class | **one `<plugin>` entry** |
| Keeps `@generated NOT` edits (JMerge) | :material-check: | :material-check: | if your launcher sets it up | :material-check: |
| Skips when the model has not changed | n/a | depends on the build | if your launcher checks | :material-check: staleness check |
| Safe in a shared JVM (`-T`, reactor, daemon) | n/a | n/a | EMF statics leak between runs | :material-check: isolated class loader |
| Same generator on every build | your IDE's | your target platform's | open version ranges float | :material-check: pinned in full |

[How it works](concepts/index.md) explains the class-loader isolation, the staleness check and the pinning.
