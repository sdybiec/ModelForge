# Goal: `modelforge:generate-all`

Generates EMF **model** code for every `.genmodel` under a directory, each in its own fresh, isolated class loader.
Not bound to a phase by default. Guide: [Generate several genmodels](../use-cases/several-genmodels.md).

```bash
mvn com.humanfactor.modelforge:modelforge-maven-plugin:generate-all \
    -Demf.modelDirectory=src/main/resources/model -Demf.outputDirectory=src/main/java
```

## Parameters

| Parameter | Property | Default | Notes |
|-----------|----------|---------|-------|
| `modelDirectory` | `emf.modelDirectory` | `src/main/resources/model` | searched at any depth for `.genmodel` files |
| `outputDirectory` | `emf.outputDirectory` | `${project.build.sourceDirectory}` | where every genmodel's `MODEL` sources are written, each in its own package |
| `forceOverwrite` | `emf.forceOverwrite` | `true` | as for [`generate`](generate.md) |
| `addCompileSourceRoot` | `emf.addCompileSourceRoot` | `true` | register `outputDirectory` as a compile source root |
| `generatorAdapterFactories` | — | — (EMF's) | as for [`generate`](generate.md) |
| `generatorClasspath` | — | — | as for [`generate`](generate.md) |
| `ignoreDynamicTemplates` | `emf.ignoreDynamicTemplates` | `false` | as for [`generate`](generate.md) |
| `skip` | `emf.skip` | `false` | skip entirely |

Unlike `generate`, it has no `projectTypes` (it generates `MODEL` only), no `uriMappings` and no staleness check:
each run generates every genmodel.

A genmodel that fails does not stop the others; the run fails at the end, naming each one that failed. A missing
model directory, or one with no `.genmodel` files, is not an error: the goal logs that there is nothing to
generate.
