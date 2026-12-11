# Goal: `modelforge:generate`

Generates EMF code from one `.genmodel`. Bound to the `generate-sources` phase by default.

```bash
mvn modelforge:generate -Demf.genmodel=model/MyModel.genmodel
```

## Parameters

Set each in the execution's `<configuration>`, or, where it has a property, with `-D` on the command line. This
table is generated from the plugin's descriptor, that is, from the goal's own source, so it lists exactly what the
installed plugin accepts.

<!-- parameters:start -->
| Parameter | Description |
|---|---|
| `addCompileSourceRoot`<br>boolean<br>`-Demf.addCompileSourceRoot` | Register each requested project type's output directory as a compile source root.<br>Default: `true` |
| `checkStaleness`<br>boolean<br>`-Demf.checkStaleness` | Skip generation when every requested output directory holds `.java` files newer than the genmodel and its sibling `.ecore`. A missing or empty output directory counts as out of date.<br>Default: `true` |
| `customProjectTypes`<br>java.util.List<com.humanfactor.modelforge.CustomProjectType> | Project types that the `generatorAdapterFactories` add, generated after `projectTypes`. Each `<customProjectType>` gives its full `<name>`, the `<workspaceDirectory>` its adapters write to, as they would in Eclipse (such as `/org.example.library.app`), and the `<outputDirectory>` that everything they write under it goes to. An output directory is not added as a compile source root, since it holds a whole project; add the folder its sources go to yourself where the build should compile them. |
| `editOutputDirectory`<br>File<br>`-Demf.editOutputDirectory` | Where generated `EDIT` sources are written (when `EDIT` is requested).<br>Default: `${project.build.directory}/generated-sources/emf-edit` |
| `editorOutputDirectory`<br>File<br>`-Demf.editorOutputDirectory` | Where generated `EDITOR` sources are written (when `EDITOR` is requested).<br>Default: `${project.build.directory}/generated-sources/emf-editor` |
| `forceOverwrite`<br>boolean<br>`-Demf.forceOverwrite` | Make a read-only generated file writable and write it, as EMF's `forceOverwrite` does. When false, EMF leaves such a file as it was and writes the new content beside it as `.<name>.new`, and the plugin warns, naming each. Overrides the genmodel's own `forceOverwrite`. (Files JMerge merges are written whatever this says; it is about read-only files only.)<br>Default: `true` |
| `generatorAdapterFactories`<br>List&lt;String&gt; | Generator adapter factories to generate through, in place of EMF's own `GenModelGeneratorAdapterFactory`: fully qualified class names, each a `GeneratorAdapterFactory` with a public static `DESCRIPTOR` or a public no-argument constructor. This is how precompiled custom templates reach a build: a factory's adapters name the template classes. (A genmodel's dynamic templates need no factory; the plugin compiles them.) Empty keeps EMF's factory; to add to EMF's generation rather than replace it, extend EMF's factory or list it too. The classes come from the plugin's dependencies or from `generatorClasspath`. |
| `generatorClasspath`<br>List&lt;File&gt; | Jars or class directories the `generatorAdapterFactories` are loaded from, besides the plugin's dependencies — for example `${project.build.outputDirectory}`, to use factories the same project compiles (bind the execution to `process-classes` so they exist). |
| `genmodel`<br>File<br>`-Demf.genmodel` | The `.genmodel` to generate from.<br>**Required.** |
| `ignoreDynamicTemplates`<br>boolean<br>`-Demf.ignoreDynamicTemplates` | Generate from the precompiled templates even when the genmodel sets `dynamicTemplates`, with a warning. By default the plugin compiles such a genmodel's templates itself, as Eclipse would: its `templateDirectory` first, EMF's own templates after, before anything is written. (EMF alone compiles none outside Eclipse, so every template would generate an empty string.) Set this where the genmodel keeps `dynamicTemplates` for the Eclipse IDE and the Maven build should use precompiled templates instead (EMF's own, or those of the named `generatorAdapterFactories`).<br>Default: `false` |
| `isolatedClassLoader`<br>boolean<br>`-Demf.isolatedClassLoader` | Run the generator in a dedicated class loader so its global EMF statics do not leak between executions. Disable only to debug against the plugin class loader.<br>Default: `true` |
| `outputDirectory`<br>File<br>`-Demf.outputDirectory` | Where generated `MODEL` sources are written.<br>Default: `${project.build.directory}/generated-sources/emf` |
| `projectTypes`<br>String[]<br>`-Demf.projectTypes` | Project types to generate: any of `MODEL`, `EDIT`, `EDITOR` and `TESTS`, each written to its own output directory. Unset, `MODEL`, unless `customProjectTypes` are given: then only those. |
| `skip`<br>boolean<br>`-Demf.skip` | Skip execution entirely.<br>Default: `false` |
| `testsOutputDirectory`<br>File<br>`-Demf.testsOutputDirectory` | Where generated `TESTS` sources are written (when `TESTS` is requested).<br>Default: `${project.build.directory}/generated-sources/emf-tests` |
| `uriMappings`<br>Properties | Extra `sourceURI -> targetURI` mappings applied to EMF's global URI map, e.g. to resolve `platform:/plugin/...` references in the genmodel. Each is a `<property>` with the source URI as its `<name>` and the target as its `<value>`; a source ending in `/` maps every URI under it. `java.util.Properties` rather than a `Map`, because Maven takes a `Map`'s keys from element names, and a URI, with its `:` and `/`, cannot be one: the only way to write such a mapping was a POM Maven refuses to parse. |
| `verbose`<br>boolean<br>`-Demf.verbose` | Verbose logging: when `true`, log every generated file. When `false` (default, compact) only the file count is logged. The file list is always available at debug level (`-X`).<br>Default: `false` |
<!-- parameters:end -->

Guides for the parameters that need one:

| Parameters | Guide |
|---|---|
| `projectTypes` and the four output directories | [Split model, edit and editor modules](../use-cases/split-modules.md) |
| `outputDirectory` with `addCompileSourceRoot` | [Generated sources or checked-in code](../use-cases/where-generated-code-lives.md) |
| `uriMappings` | [Resolve platform:/ references](../use-cases/platform-uris.md) |
| `ignoreDynamicTemplates` | [Customize code with templates](../use-cases/dynamic-templates.md) |
| `generatorAdapterFactories`, `generatorClasspath` | [Plug in your own generator](../use-cases/custom-generators.md) |
| `checkStaleness` | [The staleness check](../concepts/index.md#staleness-check) |
| `isolatedClassLoader` | [Class-loader isolation](../concepts/index.md#class-loader-isolation-the-subtle-part) |

The user properties keep their `emf.` prefix: they name EMF settings, and it keeps a migration from the plugin
ModelForge grew out of to a change of coordinates (see [Migrating](../use-cases/migrating.md)).

## What a run logs

```console
[INFO] Generating EMF model code from library.genmodel for [MODEL] into [.../target/generated-sources/emf]
[INFO] Generated 15 file(s).
```

or, when the [staleness check](../concepts/index.md#staleness-check) finds nothing to do:

```console
[INFO] EMF model code is up to date (genmodel older than generated sources); skipping.
```

The count is the files written this run, created or changed. With `verbose`, each is listed.
