# Goal: `modelforge:generate`

Generates EMF code from one `.genmodel`. Bound to the `generate-sources` phase by default.

```bash
mvn modelforge:generate -Demf.genmodel=model/MyModel.genmodel
```

## Parameters

| Parameter | Property | Default | Notes |
|-----------|----------|---------|-------|
| `genmodel` | `emf.genmodel` | — (required) | the `.genmodel` to generate from |
| `projectTypes` | `emf.projectTypes` | `MODEL` | any of `MODEL`, `EDIT`, `EDITOR`, `TESTS`; see [Split modules](../use-cases/split-modules.md) |
| `outputDirectory` | `emf.outputDirectory` | `${project.build.directory}/generated-sources/emf` | where `MODEL` sources are written |
| `editOutputDirectory` | `emf.editOutputDirectory` | `…/generated-sources/emf-edit` | where `EDIT` sources are written |
| `editorOutputDirectory` | `emf.editorOutputDirectory` | `…/generated-sources/emf-editor` | where `EDITOR` sources are written |
| `testsOutputDirectory` | `emf.testsOutputDirectory` | `…/generated-sources/emf-tests` | where `TESTS` sources are written |
| `forceOverwrite` | `emf.forceOverwrite` | `true` | make a **read-only** generated file writable and write it (EMF's `forceOverwrite`); when `false`, such a file is left as it was, its new content goes beside it as `.<name>.new`, and the plugin warns. Overrides the genmodel's own `forceOverwrite`. |
| `uriMappings` | — | — | extra `sourceURI → targetURI` entries for the global URI map, each a `<property>` with `<name>` and `<value>`; see [Resolve platform:/ references](../use-cases/platform-uris.md) |
| `addCompileSourceRoot` | `emf.addCompileSourceRoot` | `true` | register each requested output directory as a compile source root |
| `checkStaleness` | `emf.checkStaleness` | `true` | skip when every requested output is newer than the genmodel (+ sibling `.ecore`); see [the staleness check](../concepts/index.md#staleness-check) |
| `verbose` | `emf.verbose` | `false` | compact (default) logs the generated-file **count**; verbose lists **each** generated file. The list is always emitted at `-X` debug level. |
| `isolatedClassLoader` | `emf.isolatedClassLoader` | `true` | run in a dedicated class loader; see [class-loader isolation](../concepts/index.md#class-loader-isolation-the-subtle-part) |
| `generatorAdapterFactories` | — | — (EMF's) | `GeneratorAdapterFactory` class names to generate through **in place of** EMF's `GenModelGeneratorAdapterFactory`; see [Plug in your own generator](../use-cases/custom-generators.md) |
| `generatorClasspath` | — | — | jars or class directories the factories load from, besides the plugin's dependencies |
| `ignoreDynamicTemplates` | `emf.ignoreDynamicTemplates` | `false` | generate from precompiled templates even when the genmodel sets `dynamicTemplates`, whose templates the plugin otherwise compiles; see [Customize code with templates](../use-cases/dynamic-templates.md) |
| `skip` | `emf.skip` | `false` | skip entirely |

The user properties keep their `emf.` prefix: they name EMF settings, and it keeps a migration from the plugin
ModelForge grew out of to a change of coordinates (see [Migrating](../use-cases/migrating.md)).

## What a run logs

```console
[INFO] Generating EMF model code from library.genmodel for [MODEL] into [.../target/generated-sources/emf]
[INFO] Generated 19 file(s).
```

or, when the [staleness check](../concepts/index.md#staleness-check) finds nothing to do:

```console
[INFO] EMF model code is up to date (genmodel older than generated sources); skipping.
```

The count is the files written this run, created or changed. With `verbose`, each is listed.
