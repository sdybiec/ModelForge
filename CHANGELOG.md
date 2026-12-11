# Changelog

All notable changes to ModelForge are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project follows
[Semantic Versioning](https://semver.org): the public API is the plugin's goals, parameters and user
properties.

## [Unreleased]

## [1.0.6] — 2026-12-11

### Added
- **Project types a generator adapter factory adds**: `generate`'s `customProjectTypes` names a project type beyond
  `MODEL`, `EDIT`, `EDITOR` and `TESTS` by its full name, with the workspace directory its adapters write to and the
  output directory that goes to. Such types are generated after `projectTypes`; with no `projectTypes`, only they are.
  The engine's `outputDirsByType` takes such a name as a key, passed to EMF's generator as it is. New example:
  `library-custom-type`.

### Changed
- The README, docs and examples name 1.0.6, the latest release.
- **The docs site makes no request to another host.** The home page no longer shows the CI badge, loaded from
  github.com (the README on GitHub keeps it), and the header's repository link no longer fetches the repository's
  stars, forks and latest release from api.github.com: `tools/docs/overrides/partials/source.html` is Material's
  partial without the marker that makes it fetch them. The link itself stays.
- **The docs site serves its third-party assets itself**, so a page loads nothing from unpkg.com, jsDelivr or
  Google Fonts: Mermaid 11.17.2 (what `@11` resolves to today, so diagrams render as before), the asciinema
  player 3.8.0, and Roboto, Roboto Mono and Space Grotesk (Fontsource 5.3.0, latin and latin-ext; `theme.font`
  is off). `tools/docs/vendor.py` puts them in `docs/assets/vendor/` from the npm packages pinned in
  `tools/docs/vendor.json`, checking each download against its integrity hash.

## [1.0.5] — 2026-11-30

### Changed
- The README, docs and examples name 1.0.5, the latest release.
- **ModelForge is on Maven Central**, from 1.0.4: a build needs no `<repository>` entry and no token. The Install
  page, the README and the examples now say so; Install keeps the GitHub Packages setup, in a note, for 1.0.0 to
  1.0.3, which are only there. The examples build on their own with JDK 17 and Maven.
- **The docs home page shows the CI badge**, under the tagline, now that the repository is public and the badge
  loads for everyone.

### Fixed
- **Javadoc warnings in `modelforge-core`'s javadoc jar.** `GenerationEngine` linked to `GenerateMojo`, which is in
  the plugin module, so the links could not resolve; it now names the plugin's `generate` goal and links to
  `IsolatedGeneration`. `IsolatedGeneration.run`'s `factories` and `factoryClasspath` were documented on the overload
  that does not take them; each overload now documents its own parameters.

## [1.0.4] — 2026-11-29

### Added
- **A logo.** `docs/logo/` holds the mark (a steel model node around an ember core) as SVGs for light and dark
  backgrounds, small sizes and an app icon, PNGs at 16–512 px, and a `favicon.ico`. The README shows it above
  the title, switching to the dark-background mark in dark mode.
- **A docs site, [sdybiec.github.io/ModelForge](https://sdybiec.github.io/ModelForge/)**, built with MkDocs and
  Material for MkDocs from `docs/`, this changelog and RELEASING.md, in the logo's colours with a light and a dark
  mode, search, and diagrams. The README's content is now organized as pages: Get started (Install, a walk-through
  of a first generation), Use cases (a decision tree, then one page per task: where generated code lives and how
  `@generated NOT` edits survive, split modules, several genmodels, `platform:/` references, templates, custom
  generators, m2e, the engine as a library, migrating), Reference (both goals and the EMF baseline) and How it
  works (a run step by step, class-loader isolation, the staleness check). The README keeps the pitch and the
  plugin snippet, and links to the site. The site has no badges: the repository is private, so its CI badge
  loads only on github.com for users with access.
- The **Docs** workflow builds the site in strict mode on every pull request, so a broken link or anchor, a page
  left out of the nav, or a ModelForge version in the docs or README other than the latest release fails it, and
  publishes it to GitHub Pages from `main`. It replaces the Jekyll-based **Pages** workflow and `site/`.

- **Examples**, in `examples/`: four standalone projects generating from one Library model, each with a test of
  what the docs say it does. `library-basic` generates into `target/` and round-trips a library through XMI;
  `library-checked-in` commits its generated code with a `@generated NOT` edit; `library-split` generates the
  `MODEL` and `EDIT` code in two modules and labels a book with the generated item providers; `library-versions`
  generates two versions of the model with `generate-all`. CI's new **examples** job builds and tests them against
  the plugin from the same commit, on Linux and Windows, and on Linux checks that regenerating `library-checked-in`
  in place left its committed code unchanged.
- **The docs show the examples' code, checked.** The first-generation walk-through, checked-in code, split modules
  and several genmodels pages take their POM snippets from the examples, and the docs build fails if a snippet
  drifts from the example, or an example names a ModelForge version other than the latest release. The examples
  README is a docs page.
- The split-modules page now says what an edit module needs that an Eclipse workspace provides without asking,
  each found by building the example: a genmodel `modelPluginID` (without one EMF generates no edit code), the
  generated plugin class's `org.eclipse.core.runtime` at compile time, and the generated `plugin.properties` and
  icons as resources. The walk-through notes that a genmodel with no `modelPluginID` generates Java only, with no
  Eclipse plug-in files.

- **The reference pages' parameter tables are generated from the plugin descriptor**, that is, from each goal's
  `@Parameter` annotations and Javadoc, by `tools/docs/plugin_params.py`, so they list exactly what the plugin
  accepts: each parameter's type, its `-D` property, its default and its description. The docs build fails if a
  table is out of date; the **Docs** workflow builds the descriptor first.

- **A terminal recording of a generation run**, on the docs home page and in *Your first generation*: the
  `library-basic` example built from scratch, built again (up to date), then tested, played by the asciinema
  player in the logo's colours. `tools/docs/recording/record.sh` records it again from the example, in a clean
  environment; the commands are typed out, and everything they print is real.

### Changed
- The README, docs and examples name 1.0.4, the latest release.
- **The POMs' project URL is the docs site**, https://sdybiec.github.io/ModelForge/, so Maven Central and IDEs
  link there. The `<scm>` URL stays the GitHub repository.

### Fixed
- The `generate` goal's parameter descriptions (as `mvn help:describe` and the docs show them):
  `generatorClasspath`'s example rendered as `${project.build.outputDirectory</code>}`; `addCompileSourceRoot` said
  it registers `outputDirectory`, though it registers every requested project type's output directory;
  `checkStaleness` left out the sibling `.ecore` and that a missing or empty output directory counts as out of date;
  `projectTypes` did not say each type goes to its own directory.

## [1.0.3] — 2026-11-29

### Added
- **Publishing to Maven Central.** A `central` profile adds the javadoc jars and GPG signatures Central requires,
  and publishes through the Central Portal with `central-publishing-maven-plugin`; a new **Publish to Maven
  Central** workflow runs it, checking its four secrets first and skipping a version already on Central. The POMs
  gain the `<developers>` section Central requires, and the modules no longer inherit URLs with their artifactId
  appended. RELEASING.md describes the one-time setup (the `com.humanfactor` namespace, a Portal token, a signing
  key) and each release.

### Changed
- The README's examples name 1.0.2, the latest release.

## [1.0.2] — 2026-11-29

### Changed
- **The Eclipse platform under the generator is pinned in full.** Only `core.runtime` and `core.resources`
  were pinned; EMF's POMs declare the rest of the platform (`jdt.core`, `jdt.launching`, `text`,
  `debug.core`, …) as open ranges, so a fresh resolve read version metadata for 14 Eclipse artifacts and
  could pick up a newer release on any day. `modelforge-parent` now pins all 23 platform, JDT, OSGi and JNA
  artifacts, at the versions they resolved to, which CI tests: the resolved runtime is unchanged, artifact for
  artifact, and a fresh resolve, in ModelForge's build and in a consumer's, fetches no range metadata. The
  pins apply to consuming builds, since Maven reads them when it resolves the plugin. RELEASING.md gains
  *Bump EMF*, the procedure for re-pinning with a new EMF train.

### Added
- **Jars on GitHub releases.** A new **Release assets** workflow attaches `modelforge-core` and
  `modelforge-maven-plugin` jars, with their sources jars, to each published GitHub release; it can also be
  run by hand for an existing release's tag.

### Fixed
- **The Release workflow published whatever version was typed.** A `v1.0.1` override published `v1.0.1`
  artifacts. A version override must now be plain `X.Y.Z`; anything else, a leading `v` included, fails the
  run before publishing.
- **The README's installation steps did not work for `modelforge-core`.** They added the registry only as a
  `<pluginRepository>`, which Maven does not use for dependencies, so `modelforge-core` did not resolve. The
  Installation section now covers both artifacts: the plugin through `<pluginRepositories>` and
  `modelforge-core` through `<repositories>`, plus the jars attached to each GitHub release for use without
  Maven. Its plugin example now names 1.0.1.

## [1.0.1] — 2026-11-28

### Added
- **`modelforge-core`, the generation engine as a plain library jar.** The build is now multi-module: a
  `modelforge-parent` pom, `modelforge-core` (`GenerationEngine`, `IsolatedGeneration`,
  `GenerationException`, with no Maven API) and `modelforge-maven-plugin`, which depends on it. The plugin's
  coordinates, goals and parameters are unchanged. `IsolatedGeneration` is now public.

### Fixed
- **The Release workflow's idempotency guard let a 409 through.** GitHub Packages answers a GET for a
  published file with a 302 redirect to its storage, not a 200, and the guard only skipped on 200, so the
  `v1.0.0` tag push, after 1.0.0 had been published from `main`, deployed and failed with 409 Conflict. A
  2xx or 3xx now skips, a 404 deploys, and any other answer fails the run rather than deploying on an
  unknown state.
- **The docs overstated the version pinning.** Only `core.runtime` and `core.resources` are pinned; deeper
  Eclipse dependencies still resolve through their POMs' version ranges. The POM comment, README and this
  changelog now say so.

## [1.0.0] — 2026-11-28

The first release as a standalone project. ModelForge is the EMF code generator previously shipped inside
[Cambium](https://github.com/sdybiec/EMF-Model-Evolution) as `com.humanfactor.emf:emf-codegen-maven-plugin`.

### Changed
- **New coordinates and goal prefix**: `com.humanfactor.modelforge:modelforge-maven-plugin`, goals
  `modelforge:generate` and `modelforge:generate-all`, published to
  `https://maven.pkg.github.com/sdybiec/ModelForge`. The Java package is `com.humanfactor.modelforge`.
  Goals, parameters and the `emf.*` user properties are unchanged, so migrating is a change of
  coordinates (see the README).
- **Standalone build.** The generator's runtime is the EMF 2.43.0 train, with the two Eclipse platform
  bundles codegen names directly pinned (`core.runtime 3.34.0`, `core.resources 3.22.0`; EMF's POMs declare
  open ranges). The resolved runtime is identical, artifact for artifact, to `emf-codegen-maven-plugin`'s in
  Cambium. A sources jar is now published alongside the plugin.
- **The tests moved with the code**: isolation (generated Java compiles, bundle identity from the
  genmodel), `forceOverwrite`, generator adapter factories and dynamic templates, against an in-repo
  Library fixture.

### Added (since `emf-codegen-maven-plugin` 4.2.x was published)
- **Generate through other generator adapter factories**: `generatorAdapterFactories` and
  `generatorClasspath` on `generate` and `generate-all`.
- **`ignoreDynamicTemplates`** (`emf.ignoreDynamicTemplates`): generate from the precompiled templates
  even when the genmodel sets `dynamicTemplates`.

### Fixed (since `emf-codegen-maven-plugin` 4.2.x was published)
- **`forceOverwrite` did nothing**: the genmodel's own value always won. It now overrides the genmodel,
  and its default, `true`, makes a read-only generated file writable and regenerates it.
- **A genmodel that sets `dynamicTemplates` generated empty code with a successful build.** The plugin
  now compiles such a genmodel's templates itself, as Eclipse does; a template that does not compile, or
  an unmapped template directory, fails the run before anything is written, and any run that writes an
  empty file fails.
- **`uriMappings` could not be written**: it is now a `Properties`, written as
  `<property><name>…</name><value>…</value></property>`.

[Unreleased]: https://github.com/sdybiec/ModelForge/compare/v1.0.6...HEAD
[1.0.6]: https://github.com/sdybiec/ModelForge/compare/v1.0.5...v1.0.6
[1.0.5]: https://github.com/sdybiec/ModelForge/compare/v1.0.4...v1.0.5
[1.0.4]: https://github.com/sdybiec/ModelForge/compare/v1.0.3...v1.0.4
[1.0.3]: https://github.com/sdybiec/ModelForge/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/sdybiec/ModelForge/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/sdybiec/ModelForge/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/sdybiec/ModelForge/releases/tag/v1.0.0
