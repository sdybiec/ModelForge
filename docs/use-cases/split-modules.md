# Split model, edit and editor modules

EMF generates up to four kinds of code from one genmodel, and in an Eclipse workspace each goes to its own
project. ModelForge does the same in Maven: each **project type** you request is written to its own directory.

| Project type | What it is | Written to | Default |
|---|---|---|---|
| `MODEL` | the model interfaces, implementations, factory and package | `outputDirectory` | `target/generated-sources/emf` |
| `EDIT` | item providers: labels, icons, property descriptors | `editOutputDirectory` | `target/generated-sources/emf-edit` |
| `EDITOR` | a tree editor for Eclipse | `editorOutputDirectory` | `target/generated-sources/emf-editor` |
| `TESTS` | JUnit test skeletons for the model | `testsOutputDirectory` | `target/generated-sources/emf-tests` |

## One module per project type (the common layout)

Keep the genmodel in the model module and run ModelForge once in each module, asking for that module's type only.
The [`library-split`](../../examples/library-split/) example does this for `MODEL` and `EDIT`, and tests that the
generated item providers label a book:

```mermaid
flowchart LR
  gm[("library-model/model/<br/>library.genmodel")]
  subgraph model ["library-model"]
    m["generate MODEL<br/>→ target/generated-sources/emf"]
  end
  subgraph edit ["library-edit"]
    e["generate EDIT<br/>→ target/generated-sources/emf"]
  end
  gm --> m
  gm --> e
  model -- dependency --> edit
```

=== "library-model"

    <!-- example: examples/library-split/library-model/pom.xml#model -->
    ```xml
    <configuration>
      <genmodel>${project.basedir}/model/library.genmodel</genmodel>
      <!-- projectTypes defaults to MODEL -->
    </configuration>
    ```

    It depends on `org.eclipse.emf.ecore`, `org.eclipse.emf.common` and, for XMI resources,
    `org.eclipse.emf.ecore.xmi`, as in [Install](../getting-started/installation.md#3-declare-the-emf-runtime-your-generated-code-uses).

=== "library-edit"

    <!-- example: examples/library-split/library-edit/pom.xml#edit -->
    ```xml
    <configuration>
      <genmodel>${project.basedir}/../library-model/model/library.genmodel</genmodel>
      <projectTypes>
        <projectType>EDIT</projectType>
      </projectTypes>
      <editOutputDirectory>${project.build.directory}/generated-sources/emf</editOutputDirectory>
    </configuration>
    ```

    It depends on the model module and `org.eclipse.emf.edit` 2.23.0, plus `org.eclipse.emf.ecore.edit` 2.15.0 if
    the model refers to Ecore's own classes (`EObject`, `EClass`, …); the Library model does not. Two more things
    it needs follow below.

=== "library-editor"

    ```xml
    <configuration>
      <genmodel>${project.basedir}/../library-model/model/library.genmodel</genmodel>
      <projectTypes>
        <projectType>EDITOR</projectType>
      </projectTypes>
      <editorOutputDirectory>${project.build.directory}/generated-sources/emf</editorOutputDirectory>
    </configuration>
    ```

    The editor is Eclipse UI code: it compiles against the Eclipse platform's UI bundles, so this module usually
    builds where those are available. It is not in the example.

Each module's run is independent: it has its own [staleness check](../concepts/index.md#staleness-check) and its
own isolated class loader, so the modules can build in parallel (`mvn -T 4`).

## What the edit module needs

The example turned up three things a Maven build of EMF edit code needs that an Eclipse workspace provides without
asking.

### The genmodel needs a `modelPluginID`

EMF generates edit code only for a genmodel with a `modelPluginID`. Without one, a run for `EDIT` succeeds and
writes nothing (`Generated 0 file(s).`). The example's genmodel sets `modelPluginID="library-model"`.

### `org.eclipse.core.runtime`, to compile

The generated `LibraryEditPlugin` has an Eclipse half, `LibraryEditPlugin.Implementation`, which extends
`org.eclipse.core.runtime.Plugin`, an OSGi `BundleActivator`. `javac` needs both classes to compile it; outside
Eclipse nothing loads them, so the edit code runs without them. Declare them `provided`:

<!-- example: examples/library-split/library-edit/pom.xml#compile-only -->
```xml
<!-- Only to compile the generated LibraryEditPlugin: see the parent POM. -->
<dependency>
  <groupId>org.eclipse.platform</groupId>
  <artifactId>org.eclipse.core.runtime</artifactId>
  <scope>provided</scope>
</dependency>
<dependency>
  <groupId>org.eclipse.platform</groupId>
  <artifactId>org.eclipse.osgi</artifactId>
  <scope>provided</scope>
</dependency>
```

The example's parent POM pins them, `org.eclipse.core.runtime` 3.34.0 and `org.eclipse.osgi` 3.23.100 (the versions
ModelForge's own generator runs on), and excludes everything they depend on: compiling needs only these two jars.

### `plugin.properties` and the icons, at run time

The item providers read their labels from the generated `plugin.properties` (a book is labelled
`_UI_Book_type`, "Book", then its title) and their icons from `icons/`. Both are generated beside the Java, not on
the class path, so without them the first label throws `MissingResourceException: The string resource
'_UI_Book_type' could not be located`. Ship them as resources:

<!-- example: examples/library-split/library-edit/pom.xml#resources -->
```xml
<!-- The item providers read their labels from the generated plugin.properties and their icons from icons/:
     ship both, beside the classes. -->
<resources>
  <resource>
    <directory>src/main/resources</directory>
  </resource>
  <resource>
    <directory>${project.build.directory}/generated-sources/emf</directory>
    <includes>
      <include>plugin.properties</include>
      <include>icons/**</include>
    </includes>
  </resource>
</resources>
```

Then the example's test passes: the generated `LibraryItemProviderAdapterFactory` labels a book
`Book The Dispossessed`.

## Several types from one run

`projectTypes` takes more than one value, and each type still goes to its own directory:

```xml
<configuration>
  <genmodel>${project.basedir}/model/library.genmodel</genmodel>
  <projectTypes>
    <projectType>MODEL</projectType>
    <projectType>EDIT</projectType>
  </projectTypes>
</configuration>
```

This writes `target/generated-sources/emf` and `target/generated-sources/emf-edit`, and adds both as source
folders of this one module. `outputDirectory` always belongs to `MODEL`; the other output directories only matter
for the types you request.

See [`modelforge:generate`](../reference/generate.md) for every parameter.
