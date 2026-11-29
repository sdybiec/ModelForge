# Work in Eclipse (m2e)

Import the Maven project into Eclipse and ModelForge runs inside the IDE's build, with **no workspace
configuration** and no `lifecycle-mapping` boilerplate in your POM.

The plugin jar carries its own m2e lifecycle mapping (`META-INF/m2e/lifecycle-mapping-metadata.xml`), so m2e
executes the `generate` goal instead of flagging it *"Plugin execution not covered by lifecycle configuration"*:

| m2e setting | Value | Effect |
|---|---|---|
| `runOnConfiguration` | `true` | Generates on project import and on *Maven → Update Project*, so the generated sources and the source folder ModelForge adds exist straight away. |
| `runOnIncremental` | `true` | Runs on incremental builds. The [staleness check](../concepts/index.md#staleness-check) skips unless the `.genmodel` or `.ecore` changed, so saving a Java file costs nothing. |

After generating, ModelForge refreshes the output folders through m2e's `BuildContext`, so Eclipse sees the new
files without a manual refresh.

!!! note "Generate Model Code still works"
    The genmodel editor's own *Generate Model Code* command is unaffected. If both write to the same place, use
    one of them for that folder: for example, ModelForge for `target/generated-sources`, or either one for
    `src/main/java` [with `@generated NOT` merging](where-generated-code-lives.md).

`generate-all` is not mapped: it is meant to be run when the models change, not on every build.
