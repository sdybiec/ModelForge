# Generate several genmodels

`modelforge:generate-all` generates the model code for **every** `.genmodel` under a directory, at any depth. It
suits a project that keeps several, such as a versioned model with one genmodel per version, each in its own
package. The [`library-versions`](../../examples/library-versions/) example keeps two versions of the Library model,
version 2 adding an `isbn` to `Book`:

```text
src/main/resources/model/
├── library-1.0.ecore    library-1.0.genmodel   → org.example.library.v1
└── library-2.0.ecore    library-2.0.genmodel   → org.example.library.v2
```

Each `.ecore` names its own package (`v1`, `v2`) and namespace URI (`…/library/1.0`, `…/library/2.0`), and both
genmodels use the base package `org.example.library`, so the two versions' code sits side by side. Keeping the
models under `src/main/resources` also puts the `.ecore` files in the jar, where code that reads older data can
find them.

## Run it on every build

Bind `generate-all` to `generate-sources` and write to `target/`, as the example does:

<!-- example: examples/library-versions/pom.xml#plugin -->
```xml
<plugin>
  <groupId>com.humanfactor.modelforge</groupId>
  <artifactId>modelforge-maven-plugin</artifactId>
  <version>1.0.3</version>
  <executions>
    <execution>
      <id>generate-all-versions</id>
      <phase>generate-sources</phase>
      <goals><goal>generate-all</goal></goals>
      <configuration>
        <modelDirectory>${project.basedir}/src/main/resources/model</modelDirectory>
        <outputDirectory>${project.build.directory}/generated-sources/emf</outputDirectory>
      </configuration>
    </execution>
  </executions>
</plugin>
```

```console
[INFO] Generating EMF model code for 2 genmodel(s) into .../library-versions/target/generated-sources/emf
[INFO]   library-1.0.genmodel -> 15 file(s)
[INFO]   library-2.0.genmodel -> 15 file(s)
[INFO] Generated 30 file(s) from 2 of 2 genmodel(s).
```

Unlike `generate`, `generate-all` has no staleness check: bound like this it runs the generator for every genmodel
on every build. It writes only files whose content changed, so a build with no model change reports
`-> 0 file(s)` for each. The example's test checks that both versions are there and that only version 2 has an
`isbn`.

## Or run it by hand

`generate-all` is **not bound to a phase** by default: leave out the `<execution>` and run it when the models
change, typically into `src/main/java` so the generated code is committed
([Generated sources or checked-in code](where-generated-code-lives.md)):

```bash
mvn com.humanfactor.modelforge:modelforge-maven-plugin:generate-all \
    -Demf.modelDirectory=src/main/resources/model -Demf.outputDirectory=src/main/java
```

With the plugin group in your `settings.xml` ([Install](../getting-started/installation.md#2-add-the-registry-and-modelforge)),
that is `mvn modelforge:generate-all …`.

## Each genmodel in its own run

The EMF generator keeps process-wide state: the package registry, the URI map. Several genmodels generated in one
class loader could see each other's packages. `generate-all` gives each genmodel **its own fresh, isolated class
loader**, so the runs never cross-talk, and since each genmodel declares its own package they all write into
distinct sub-packages of one `outputDirectory`.

```mermaid
flowchart LR
  dir[("model directory")] --> a["library-1.0.genmodel"] & b["library-2.0.genmodel"]
  a --> la["fresh class loader"] --> out
  b --> lb["fresh class loader"] --> out
  out[("outputDirectory<br/>org/example/library/v1/ · v2/")]
```

Each genmodel is reported as it finishes. One that fails does not stop the others: the run fails at the end,
naming every genmodel that failed.

It generates `MODEL` code only, and takes no `uriMappings`, so each genmodel must resolve on its own. The
parameters are in [`modelforge:generate-all`](../reference/generate-all.md).
