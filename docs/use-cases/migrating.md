# Migrate to ModelForge

## From `emf-codegen-maven-plugin`

ModelForge is the code generator previously shipped inside [Cambium](https://github.com/sdybiec/EMF-Model-Evolution)
as `com.humanfactor.emf:emf-codegen-maven-plugin`. Migrating is a change of coordinates and prefix:

| | Before | ModelForge |
|---|---|---|
| groupId | `com.humanfactor.emf` | `com.humanfactor.modelforge` |
| artifactId | `emf-codegen-maven-plugin` | `modelforge-maven-plugin` |
| goal prefix | `emf-codegen:generate` | `modelforge:generate` |
| registry | `maven.pkg.github.com/sdybiec/EMF-Model-Evolution` (a token to read) | Maven Central, from 1.0.4 (no `<repository>`, no token) |

Goals, parameters and `emf.*` user properties are unchanged. ModelForge 1.0.0 also includes the fixes made after
`emf-codegen-maven-plugin` 4.2.x was published; see the [changelog](../../CHANGELOG.md).

## From Eclipse's *Generate Model Code*

Keep generating where you do now:

- If the generated code is committed in your Eclipse projects' `src` folders, point ModelForge there:
  `outputDirectory` at `src/main/java` (or the folder your project uses) and `addCompileSourceRoot` off. JMerge
  merges into the same files the IDE did, so `@generated NOT` members carry over. See
  [Generated sources or checked-in code](where-generated-code-lives.md).
- If the genmodel refers to other projects or to a template directory, map them with
  [`uriMappings`](platform-uris.md).
- For edit and editor code in their own projects, follow [Split model, edit and editor modules](split-modules.md).

Build once and compare with what the IDE generated: they are the same generator, so a difference points to a
setting, most often a missing URI mapping or a different EMF version (see the [EMF baseline](../reference/emf-baseline.md)).

## From an `exec:java` launcher

Replace the `exec-maven-plugin` execution and your launcher class with the `generate` goal, and drop the EMF
codegen dependencies you declared for the launcher: ModelForge carries them. Keep the EMF runtime dependencies
that the generated code compiles against ([Install, step 3](../getting-started/installation.md#2-declare-the-emf-runtime-your-generated-code-uses)).
