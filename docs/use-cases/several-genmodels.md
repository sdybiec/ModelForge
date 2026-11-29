# Generate several genmodels

`modelforge:generate-all` generates the model code for **every** `.genmodel` under a directory, at any depth. It
suits a project that keeps several, such as a versioned model with one genmodel per version, each in its own
version-suffixed package.

```text
src/main/resources/model/
├── library-1.0.0.ecore    library-1.0.0.genmodel   → org.example.library.v100
├── library-1.1.0.ecore    library-1.1.0.genmodel   → org.example.library.v110
└── library-2.0.0.ecore    library-2.0.0.genmodel   → org.example.library.v200
```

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

Each genmodel is reported as it finishes. One that fails does not stop the others: the run fails at the end,
naming every genmodel that failed.

```console
[INFO] Generating EMF model code for 3 genmodel(s) into .../src/main/java
[INFO]   library-1.0.0.genmodel -> <n> file(s)
[INFO]   library-1.1.0.genmodel -> <n> file(s)
[INFO]   library-2.0.0.genmodel -> <n> file(s)
[INFO] Generated <total> file(s) from 3 of 3 genmodel(s).
```

```mermaid
flowchart LR
  dir[("model directory")] --> a["library-1.0.0.genmodel"] & b["library-1.1.0.genmodel"] & c["library-2.0.0.genmodel"]
  a --> la["fresh class loader"] --> out
  b --> lb["fresh class loader"] --> out
  c --> lc["fresh class loader"] --> out
  out[("outputDirectory<br/>v100/ · v110/ · v200/")]
```

## When it runs

`generate-all` is **not bound to a phase**: run it when the models change, typically into `src/main/java` so the
generated code is committed ([Generated sources or checked-in code](where-generated-code-lives.md)). To run it on
every build instead, bind it:

```xml
<execution>
  <id>generate-all-models</id>
  <phase>generate-sources</phase>
  <goals><goal>generate-all</goal></goals>
  <configuration>
    <modelDirectory>${project.basedir}/src/main/resources/model</modelDirectory>
    <outputDirectory>${project.build.directory}/generated-sources/emf</outputDirectory>
  </configuration>
</execution>
```

Bound like this it regenerates every genmodel on every build: unlike `generate`, it has no staleness check.

It generates `MODEL` code only, and takes no `uriMappings`, so each genmodel must resolve on its own. The
parameters are in [`modelforge:generate-all`](../reference/generate-all.md).
