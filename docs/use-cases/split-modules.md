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

Keep the genmodel in the model module and run ModelForge once in each module, asking for that module's type only:

```mermaid
flowchart LR
  gm[("model/<br/>Library.genmodel")]
  subgraph model ["library-model"]
    m["generate MODEL<br/>→ target/generated-sources/emf"]
  end
  subgraph edit ["library-edit"]
    e["generate EDIT<br/>→ target/generated-sources/emf"]
  end
  subgraph editor ["library-editor"]
    d["generate EDITOR<br/>→ target/generated-sources/emf"]
  end
  gm --> m
  gm --> e
  gm --> d
  model -- dependency --> edit -- dependency --> editor
```

=== "library-model"

    ```xml
    <configuration>
      <genmodel>${project.basedir}/model/Library.genmodel</genmodel>
      <!-- projectTypes defaults to MODEL -->
    </configuration>
    ```

=== "library-edit"

    ```xml
    <configuration>
      <genmodel>${project.basedir}/../library-model/model/Library.genmodel</genmodel>
      <projectTypes>
        <projectType>EDIT</projectType>
      </projectTypes>
      <editOutputDirectory>${project.build.directory}/generated-sources/emf</editOutputDirectory>
    </configuration>
    ```

    Generated `EDIT` code compiles against `org.eclipse.emf.edit` 2.23.0 and `org.eclipse.emf.ecore.edit` 2.15.0
    (both on Maven Central), and against the model module, so declare all three as dependencies.

=== "library-editor"

    ```xml
    <configuration>
      <genmodel>${project.basedir}/../library-model/model/Library.genmodel</genmodel>
      <projectTypes>
        <projectType>EDITOR</projectType>
      </projectTypes>
      <editorOutputDirectory>${project.build.directory}/generated-sources/emf</editorOutputDirectory>
    </configuration>
    ```

    The editor is Eclipse UI code: it compiles against the Eclipse platform's UI bundles, so this module usually
    builds where those are available.

Each module's run is independent: it has its own [staleness check](../concepts/index.md#staleness-check) and its
own isolated class loader, so the modules can build in parallel (`mvn -T 4`).

## Several types from one run

`projectTypes` takes more than one value, and each type still goes to its own directory:

```xml
<configuration>
  <genmodel>${project.basedir}/model/Library.genmodel</genmodel>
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
