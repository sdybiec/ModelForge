# Plug in your own generator

The EMF generator chooses its templates through a **generator adapter factory**. Write your own, whose adapters
name your precompiled template classes in `getJETEmitterDescriptors()`, and tell ModelForge to generate through it
with `generatorAdapterFactories`. This suits templates that ship as a library rather than as a project directory
(for those, see [Customize code with templates](dynamic-templates.md)), and it needs no compiler at generation
time.

```xml
<execution>
  <phase>process-classes</phase> <!-- (1)! -->
  <goals><goal>generate</goal></goals>
  <configuration>
    <genmodel>${project.basedir}/model/MyModel.genmodel</genmodel>
    <projectTypes>EDITOR</projectTypes>
    <generatorAdapterFactories>
      <factory>com.example.codegen.MyGeneratorAdapterFactory</factory>
    </generatorAdapterFactories>
    <generatorClasspath>
      <element>${project.build.outputDirectory}</element> <!-- (2)! -->
    </generatorClasspath>
  </configuration>
</execution>
```

1.  `process-classes`, so that the factory this project compiles exists before the generator runs.
2.  Where the factory class is loaded from: here, this project's own compiled classes.

## In place of EMF's, not beside it

Two factories registered for the GenModel package would each generate every file. A factory that only changes
some templates should **extend** `GenModelGeneratorAdapterFactory` and override the adapters it changes. To run an
additional factory beside EMF's, list
`org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory` too.

## Project types of your own

A factory can add a project type of its own, beyond EMF's `MODEL`, `EDIT`, `EDITOR` and `TESTS`, as one that
generates a separate plug-in does: its adapters answer `canGenerate` and `doGenerate` for that type's name, and
write where they would in an Eclipse workspace. Name such a type in `customProjectTypes`, with the workspace
directory its adapters write to and the directory that goes to:

```xml
<customProjectTypes>
  <customProjectType>
    <name>org.example.codegen.ReportProject</name> <!-- (1)! -->
    <workspaceDirectory>/library.report</workspaceDirectory> <!-- (2)! -->
    <outputDirectory>${project.build.directory}/report</outputDirectory>
  </customProjectType>
</customProjectTypes>
```

1.  The type's full name, as the factory gives it to EMF's generator.
2.  Everything the adapters write under `platform:/resource/library.report/` is written under `outputDirectory`.

Custom types are generated after the `projectTypes`, in the order given. With `customProjectTypes` and no
`projectTypes`, only the custom types are generated. An output directory holds a whole project, so it is not added as
a compile source root; add the folder its sources go to where the build should compile them. The
[`library-custom-type`](https://github.com/sdybiec/ModelForge/tree/main/examples/library-custom-type) example
generates one.

## How a factory is created

From a `public static GeneratorAdapterFactory.Descriptor DESCRIPTOR` the class declares itself, otherwise from its
public no-argument constructor. A `DESCRIPTOR` inherited from EMF's factory does not count, since it would create
EMF's factory and not the one named.

## Where it is loaded from

Either the plugin's own dependencies (declare the factory's jar under the plugin's `<dependencies>`), or
`generatorClasspath`, through a class loader whose parent holds the plugin's EMF:

```mermaid
flowchart TB
  jdk["JDK"] --> plugin["plugin class loader<br/>ModelForge + EMF codegen"]
  plugin --> gcp["generatorClasspath loader<br/>your factory and template classes"]
```

Either way the factory must **not** bring its own copy of EMF codegen, or it is not a `GeneratorAdapterFactory` as
the plugin sees it. The plugin refuses that case, a class it cannot load, and a `generatorClasspath` element that
does not exist, each naming the remedy.

`generate-all` takes the same two parameters.
