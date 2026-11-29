# EMF baseline

ModelForge 1.0 generates with the **EMF 2.43.0 release train** (Eclipse 2025-09 / 4.37), all from Maven Central.
The train is carried inside the plugin, so consuming projects add none of it to their classpath.

| Artifact | Version | Role |
|---|---|---|
| `org.eclipse.emf.codegen.ecore` | 2.43.0 | the generator and its templates |
| `org.eclipse.emf.codegen` | 2.27.0 | JET and JMerge |
| `org.eclipse.emf.common` | 2.43.0 | |
| `org.eclipse.emf.ecore` | 2.40.0 | |
| `org.eclipse.emf.ecore.xmi` | 2.39.0 | reads `.genmodel` and `.ecore` files |

## The Eclipse platform underneath is pinned in full

The generator's runtime is the same on every build: `core.runtime 3.34.0`, `core.resources 3.22.0` and every other
platform, JDT, OSGi and JNA artifact codegen pulls in. EMF's POMs declare the platform bundles as open ranges
(`core.runtime [3.9.0,4.0.0)`, `jdt.core [3.26.0,4.0.0)`, …), which unpinned float to the newest compatible
release on every resolve. The pins live in `modelforge-parent` and apply to your build too, since Maven reads them
when it resolves the plugin.

## Generating with a different EMF

Bump the `emf.*` properties in ModelForge's `pom.xml` **together** (an older `common` with a newer `codegen` fails
with `NoSuchMethodError: CommonUtil.newURL(String)`), then re-pin the platform; see
[Bump EMF](../../RELEASING.md#bump-emf).

The EMF runtime your **generated** code compiles against is your project's own dependency:
[Install, step 3](../getting-started/installation.md#2-declare-the-emf-runtime-your-generated-code-uses).
