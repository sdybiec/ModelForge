<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/logo/modelforge-mark-dark.svg">
  <img src="docs/logo/modelforge-mark.svg" alt="ModelForge logo" width="96" height="96">
</picture>

# ModelForge

[![CI](https://github.com/sdybiec/ModelForge/actions/workflows/ci.yml/badge.svg)](https://github.com/sdybiec/ModelForge/actions/workflows/ci.yml)
[![Docs](https://img.shields.io/badge/docs-sdybiec.github.io%2FModelForge-E8641B)](https://sdybiec.github.io/ModelForge/)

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
  <version>1.0.5</version>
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
ModelForge is on Maven Central, so the snippet above is all a build needs: no `<repository>`, no token. See
[Install](docs/getting-started/installation.md).

## Documentation

**[sdybiec.github.io/ModelForge](https://sdybiec.github.io/ModelForge/)**, built from [`docs/`](docs/):

| You want to… | Read |
|---|---|
| Add ModelForge to a build | [Install](docs/getting-started/installation.md) · [Your first generation](docs/getting-started/first-generation.md) |
| Start from a project that works | [Examples](examples/README.md): four small projects CI builds and tests |
| Find the setup for your project | [Use cases](docs/use-cases/index.md), starting with a decision tree |
| Keep hand edits to generated code | [Generated sources or checked-in code](docs/use-cases/where-generated-code-lives.md) |
| Generate edit and editor code | [Split model, edit and editor modules](docs/use-cases/split-modules.md) |
| Generate many genmodels | [Generate several genmodels](docs/use-cases/several-genmodels.md) |
| Use your own templates or generator | [Templates](docs/use-cases/dynamic-templates.md) · [Generators](docs/use-cases/custom-generators.md) |
| Look up a parameter | [`generate`](docs/reference/generate.md) · [`generate-all`](docs/reference/generate-all.md) · [EMF baseline](docs/reference/emf-baseline.md) |
| Understand isolation and the staleness check | [How it works](docs/concepts/index.md) |
| Move from `emf-codegen-maven-plugin` or Eclipse | [Migrating](docs/use-cases/migrating.md) |

What changed in each release: [CHANGELOG.md](CHANGELOG.md).

## Building

JDK 17+ and Maven 3.6.3+: `mvn verify`. The build has two modules under the `modelforge-parent` pom:
`modelforge-core` (the engine, with the tests and fixtures) and `modelforge-maven-plugin` (the goals). Releasing is
described in [RELEASING.md](RELEASING.md); the docs site in [Building](docs/project/building.md#the-docs-site).

## License

[Eclipse Public License 2.0](LICENSE). ModelForge runs the Eclipse EMF code generator; Eclipse and EMF are
trademarks of the Eclipse Foundation, and ModelForge is not affiliated with or endorsed by it.
