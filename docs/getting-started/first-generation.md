# Your first generation

This walks through generating the model code for a small Library model (libraries, the writers and the books they
hold) and using it, in a project with no other code. It is the
[`library-basic`](../../examples/library-basic/) example, which CI builds and tests on every change, so you can
also just copy it. It needs only JDK 17 and Maven: ModelForge and EMF both come from Maven Central, as [Install](installation.md) says.

## See it run

<div class="mf-cast" data-cast="../assets/casts/generation-run.cast">
<a href="https://sdybiec.github.io/ModelForge/getting-started/first-generation/#see-it-run">▶ Watch the
recording</a> on the docs site.
</div>

The whole walk-through in 25 seconds: the `library-basic` example built from scratch, built again, then tested.
The commands are typed out for the recording, and everything they print is real.
[`tools/docs/recording/`](../../tools/docs/recording/record.sh) records it again.

## 1. Put the model in the project

A genmodel and the `.ecore` it refers to, side by side:

```text
library-basic/
├── pom.xml
├── model/
│   ├── library.ecore      ← the metamodel: Library, Writer, Book, BookCategory
│   └── library.genmodel   ← how to generate it: base package org.example, XMI resources
└── src/test/java/…/LibraryRoundTripTest.java
```

Use your own model, or the example's:
[`library.ecore`](../../examples/library-basic/model/library.ecore) and
[`library.genmodel`](../../examples/library-basic/model/library.genmodel).

## 2. Add the EMF runtime and the plugin

The dependencies are what the **generated** code compiles against. The generator itself is inside the plugin, so
you declare none of it:

<!-- example: examples/library-basic/pom.xml#dependencies -->
```xml
<!-- What the generated code compiles against. The generator itself is inside the plugin. -->
<dependency>
  <groupId>org.eclipse.emf</groupId>
  <artifactId>org.eclipse.emf.ecore</artifactId>
  <version>2.40.0</version>
</dependency>
<dependency>
  <groupId>org.eclipse.emf</groupId>
  <artifactId>org.eclipse.emf.common</artifactId>
  <version>2.43.0</version>
</dependency>
<!-- The genmodel's resource type is XMI: the generated LibraryResourceImpl extends XMIResourceImpl. -->
<dependency>
  <groupId>org.eclipse.emf</groupId>
  <artifactId>org.eclipse.emf.ecore.xmi</artifactId>
  <version>2.39.0</version>
</dependency>
```

Then the plugin, under `<build><plugins>`:

<!-- example: examples/library-basic/pom.xml#plugin -->
```xml
<plugin>
  <groupId>com.humanfactor.modelforge</groupId>
  <artifactId>modelforge-maven-plugin</artifactId>
  <version>1.0.4</version>
  <executions>
    <execution>
      <!-- No <phase>: generate binds to generate-sources, so it runs before compile. -->
      <goals><goal>generate</goal></goals>
      <configuration>
        <genmodel>${project.basedir}/model/library.genmodel</genmodel>
      </configuration>
    </execution>
  </executions>
</plugin>
```

With no `projectTypes` it generates `MODEL` code only. ModelForge comes from Maven Central, so the POM needs no
`<repository>` entry. The whole file:
[`examples/library-basic/pom.xml`](../../examples/library-basic/pom.xml).

## 3. Build

```console
$ mvn compile
[INFO] --- modelforge:1.0.4:generate (default) @ library-basic ---
[INFO] Generating EMF model code from library.genmodel for [MODEL] into [.../library-basic/target/generated-sources/emf]
[INFO] Generated 15 file(s).
[INFO] Compiling 15 source files with javac [debug release 17] to target/classes
[INFO] BUILD SUCCESS
```

The generated code went to `target/generated-sources/emf`, which ModelForge registered as a source folder, so
`javac` compiled it with no further configuration:

```text
target/generated-sources/emf/org/example/library/
├── Book, BookCategory, Library, Writer     ← interfaces and enum
├── LibraryFactory, LibraryPackage          ← factory and metamodel
├── impl/   BookImpl, LibraryImpl, WriterImpl,
│           LibraryFactoryImpl, LibraryPackageImpl
└── util/   LibraryAdapterFactory, LibrarySwitch,
            LibraryResourceFactoryImpl, LibraryResourceImpl
```

The package is `org.example.library`: the genmodel's base package, then the `.ecore`'s package name.

!!! tip "Only Java, no Eclipse plug-in files"
    This genmodel sets no `modelPluginID`, so EMF generates the Java alone. With one, it also writes the files
    an Eclipse plug-in project needs (`plugin.xml`, `plugin.properties`, `build.properties`,
    `META-INF/MANIFEST.MF`) beside the code: harmless in `target/`, clutter in `src/main/java`. Keep
    `modelPluginID` if you ship the model as an OSGi bundle, or generate edit code: EMF generates no edit code
    without it ([Split modules](../use-cases/split-modules.md)).

## 4. Use it

The generated API is ordinary Java. The example's test builds a library, saves it as XMI with the generated
resource factory, and loads it back:

```java
Library library = LibraryFactory.eINSTANCE.createLibrary();
library.setName("City Library");
Writer writer = LibraryFactory.eINSTANCE.createWriter();
writer.setName("Ursula K. Le Guin");
Book book = LibraryFactory.eINSTANCE.createBook();
book.setTitle("The Dispossessed");
book.setAuthor(writer); // the opposite end, writer.getBooks(), is kept in step
library.getWriters().add(writer);
library.getBooks().add(book);
```

The whole test: [`LibraryRoundTripTest`](../../examples/library-basic/src/test/java/org/example/library/LibraryRoundTripTest.java).

## 5. Build again

```console
$ mvn compile
[INFO] --- modelforge:1.0.4:generate (default) @ library-basic ---
[INFO] EMF model code is up to date (genmodel older than generated sources); skipping.
[INFO] Nothing to compile - all classes are up to date.
```

Nothing in the model changed, so nothing is generated. Change the `.ecore` or the `.genmodel` and the next build
regenerates. To force it, delete `target/generated-sources/emf` or run with `-Demf.checkStaleness=false`; see
[the staleness check](../concepts/index.md#staleness-check).

## Where next

- To customize generated methods and keep the changes across regenerations, generate into `src/main/java`:
  [Generated sources or checked-in code](../use-cases/where-generated-code-lives.md).
- For the edit code too: [Split model, edit and editor modules](../use-cases/split-modules.md).
- The other examples: [Examples](examples.md).
- Every parameter: [`modelforge:generate`](../reference/generate.md).
