# Your first generation

This walks through generating the model code for a small Library model (books, writers and the library that
holds them) and compiling it, in a project with no other code. It assumes you have done steps 1 and 2 of
[Install](installation.md).

## 1. Put the model in the project

A genmodel and the `.ecore` it refers to, side by side. Here the genmodel's base package is
`org.example.library` and its resource type XMI:

```text
library-model/
├── pom.xml
└── model/
    ├── library.ecore      ← the metamodel: Book, Writer, Library
    └── library.genmodel   ← how to generate it
```

If you have a model already, use it. If not, the one above is in ModelForge's own test fixtures:
[`library.ecore`](../../modelforge-core/src/test/resources/fixtures/library/library.ecore) and
[`library.genmodel`](../../modelforge-core/src/test/resources/fixtures/library/library.genmodel).

## 2. Add the plugin and the EMF runtime

```xml
<project>
  <modelVersion>4.0.0</modelVersion>
  <groupId>org.example</groupId>
  <artifactId>library-model</artifactId>
  <version>1.0.0-SNAPSHOT</version>

  <properties>
    <maven.compiler.release>17</maven.compiler.release>
  </properties>

  <dependencies> <!-- (1)! -->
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
    <dependency>
      <groupId>org.eclipse.emf</groupId>
      <artifactId>org.eclipse.emf.ecore.xmi</artifactId> <!-- (2)! -->
      <version>2.39.0</version>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>com.humanfactor.modelforge</groupId>
        <artifactId>modelforge-maven-plugin</artifactId>
        <version>1.0.3</version>
        <executions>
          <execution> <!-- (3)! -->
            <goals><goal>generate</goal></goals>
            <configuration>
              <genmodel>${project.basedir}/model/library.genmodel</genmodel>
            </configuration>
          </execution>
        </executions>
      </plugin>
    </plugins>
  </build>
</project>
```

1.  What the **generated** code compiles against. The generator itself is inside the plugin: you declare none of
    it.
2.  Because this genmodel's resource type is XMI: the generated `LibraryResourceImpl` extends `XMIResourceImpl`.
3.  No `<phase>`: `generate` binds to `generate-sources`, so it runs before `compile`. With no `projectTypes` it
    generates `MODEL` code only.

The `<pluginRepositories>` entry from [Install](installation.md#2-add-the-registry-and-modelforge) goes in this POM
too.

## 3. Build

```console
$ mvn compile
[INFO] --- modelforge:1.0.3:generate (default) @ library-model ---
[INFO] Generating EMF model code from library.genmodel for [MODEL] into [.../library-model/target/generated-sources/emf]
[INFO] Generated 19 file(s).
[INFO] Compiling 15 source files with javac [debug release 17] to target/classes
[INFO] BUILD SUCCESS
```

The generated code went to `target/generated-sources/emf`, which ModelForge registered as a source folder, so
`javac` compiled it with no further configuration:

```text
target/generated-sources/emf/
├── org/example/library/library100/
│   ├── Book, BookCategory, Library, Writer     ← interfaces and enum
│   ├── LibraryFactory, LibraryPackage          ← factory and metamodel
│   ├── impl/   BookImpl, LibraryImpl, WriterImpl,
│   │           LibraryFactoryImpl, LibraryPackageImpl
│   └── util/   LibraryAdapterFactory, LibrarySwitch,
│               LibraryResourceFactoryImpl, LibraryResourceImpl
└── META-INF/, build.properties,
    plugin.properties, plugin.xml               ← Eclipse plug-in files
```

The generator also writes the plug-in files EMF would put in an Eclipse project. A plain Maven build ignores them;
they matter only if you also ship the model as an OSGi bundle.

The package is `org.example.library.library100`: the genmodel's base package, then the `.ecore`'s package name.

## 4. Build again

```console
$ mvn compile
[INFO] --- modelforge:1.0.3:generate (default) @ library-model ---
[INFO] EMF model code is up to date (genmodel older than generated sources); skipping.
```

Nothing in the model changed, so nothing is generated. Change the `.ecore` or the `.genmodel` and the next build
regenerates. To force it, delete `target/generated-sources/emf` or run with `-Demf.checkStaleness=false`; see
[the staleness check](../concepts/index.md#staleness-check).

## Where next

- To customize generated methods and keep the changes across regenerations, generate into `src/main/java`:
  [Generated sources or checked-in code](../use-cases/where-generated-code-lives.md).
- For the edit and editor code too: [Split model, edit and editor modules](../use-cases/split-modules.md).
- Every parameter: [`modelforge:generate`](../reference/generate.md).
