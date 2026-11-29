# Customize code with templates

EMF generates every file from a JET template. A genmodel with `dynamicTemplates="true"` and a `templateDirectory`
generates from the templates in that directory first and EMF's own after, so the directory can hold whole
templates or only the include files EMF's templates look for. ModelForge honours both settings in a Maven build,
the way Eclipse does in the IDE.

```mermaid
flowchart LR
  td["templateDirectory<br/>your .javajet templates"] --> jc["JETCompiler<br/>template → Java"]
  emf["EMF's own templates"] --> jc
  jc --> javac["javac<br/>(or ECJ on a JRE)"]
  javac --> chk{"all compiled?"}
  chk -- no --> fail["fail, naming the template;<br/>nothing written"]
  chk -- yes --> gen["generate"]
```

## Why this needs ModelForge

Inside Eclipse, EMF compiles dynamic templates as it generates. Outside one it compiles none: `JETEmitter`
compiles only when `EMFPlugin.IS_ECLIPSE_RUNNING`, and the precompiled classes are skipped too. So every template
would generate an empty string, and generating in place JMerge would empty the existing files of every `@generated`
member. (Measured on EMF 2.43: a 59,448-byte generated editor came back as 5,825 bytes, from a successful build.)

## What ModelForge does

It compiles the templates itself, so `templateDirectory` means in the build what it means in the IDE:

- each adapter's own template path is used, with `JETCompiler`, and the Java is compiled with the JDK's compiler,
  or with ECJ (which the plugin carries) when Maven runs on a JRE;
- a compiled class keeps its template's package and class, with `_` appended as EMF does in the IDE (`Editor`
  becomes `Editor_`), so that it does not collide with EMF's precompiled class of that name;
- icons (`edit/Item.gif`, …) and merge rules (`emf-merge.xml`) are taken from the template directory too, as in
  the IDE;
- everything is compiled **before anything is written**. A template that does not compile fails the run, naming
  the template and the compiler's message, and leaves the output as it was.

With no `templateDirectory`, the compiled templates are EMF's own, and they generate byte-identical output to the
precompiled classes, fresh and in place, for all four project types. Compiling costs a few seconds per genmodel.

## Map the template directory

A `templateDirectory` such as `/my.project/templates` is a workspace path, and outside Eclipse there is no
workspace. Map its project with `uriMappings`, both URIs ending in `/`:

```xml
<uriMappings>
  <property>
    <name>platform:/resource/my.project/</name>
    <value>file:${project.basedir}/</value>
  </property>
</uriMappings>
```

An unmapped template directory is refused before anything is written. EMF would otherwise fall through to its own
templates without a word. More on mappings: [Resolve platform:/ references](platform-uris.md).

## Use the precompiled templates instead

Where the genmodel keeps `dynamicTemplates` for the IDE but the build should use the precompiled templates, set
`ignoreDynamicTemplates` (`-Demf.ignoreDynamicTemplates=true`). The attribute is turned off on the loaded genmodel,
with a warning, and the genmodel file is not changed.

## The empty-file guard

A run that writes any **empty** file fails, naming it. That catches a precompiled template class that could not be
loaded: EMF's adapters skip a missing class quietly, and the template then generates nothing.

Templates that ship as a library rather than as a project directory take the other route:
[Plug in your own generator](custom-generators.md).
