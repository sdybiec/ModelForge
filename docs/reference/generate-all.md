# Goal: `modelforge:generate-all`

Generates EMF **model** code for every `.genmodel` under a directory, each in its own fresh, isolated class loader.
Not bound to a phase by default. Guide: [Generate several genmodels](../use-cases/several-genmodels.md).

```bash
mvn com.humanfactor.modelforge:modelforge-maven-plugin:generate-all \
    -Demf.modelDirectory=src/main/resources/model -Demf.outputDirectory=src/main/java
```

## Parameters

Generated from the plugin's descriptor, like [`generate`](generate.md#parameters)'s:

<!-- parameters:start -->
| Parameter | Description |
|---|---|
| `addCompileSourceRoot`<br>boolean<br>`-Demf.addCompileSourceRoot` | Register `outputDirectory` as a compile source root.<br>Default: `true` |
| `forceOverwrite`<br>boolean<br>`-Demf.forceOverwrite` | Make a read-only generated file writable and write it, as EMF's `forceOverwrite` does. When false, EMF leaves such a file as it was and writes the new content beside it as `.<name>.new`, and the plugin warns, naming each. Overrides the genmodel's own `forceOverwrite`. (Files JMerge merges are written whatever this says; it is about read-only files only.)<br>Default: `true` |
| `generatorAdapterFactories`<br>List&lt;String&gt; | Generator adapter factories to generate every genmodel through, in place of EMF's own; as for `generate`'s parameter of the same name. |
| `generatorClasspath`<br>List&lt;File&gt; | Jars or class directories the `generatorAdapterFactories` load from; as for `generate`. |
| `ignoreDynamicTemplates`<br>boolean<br>`-Demf.ignoreDynamicTemplates` | Generate from the precompiled templates even when the genmodel sets `dynamicTemplates`, with a warning. By default the plugin compiles such a genmodel's templates itself, as Eclipse would: its `templateDirectory` first, EMF's own templates after, before anything is written. (EMF alone compiles none outside Eclipse, so every template would generate an empty string.) Set this where the genmodel keeps `dynamicTemplates` for the Eclipse IDE and the Maven build should use precompiled templates instead (EMF's own, or those of the named `generatorAdapterFactories`).<br>Default: `false` |
| `modelDirectory`<br>File<br>`-Demf.modelDirectory` | Root directory scanned (recursively) for `.genmodel` files.<br>Default: `src/main/resources/model` |
| `outputDirectory`<br>File<br>`-Demf.outputDirectory` | Where generated `MODEL` sources are written (each genmodel routes to its own package).<br>Default: `${project.build.sourceDirectory}` |
| `skip`<br>boolean<br>`-Demf.skip` | Skip execution entirely.<br>Default: `false` |
<!-- parameters:end -->

Unlike `generate`, it has no `projectTypes` (it generates `MODEL` only), no `uriMappings` and no staleness check:
each run generates every genmodel.

A genmodel that fails does not stop the others; the run fails at the end, naming each one that failed. A missing
model directory, or one with no `.genmodel` files, is not an error: the goal logs that there is nothing to
generate.
