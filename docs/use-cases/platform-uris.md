# Resolve platform:/ references

A genmodel written in Eclipse often refers to other models by workspace or plug-in URI: a `usedGenPackages` entry
such as `platform:/plugin/some.other.model/model/Other.genmodel`, or a `templateDirectory` such as
`/my.project/templates`. Outside Eclipse there is no workspace and no installed plug-ins, so tell ModelForge where
those URIs point with `uriMappings`:

```xml
<configuration>
  <genmodel>${project.basedir}/model/MyModel.genmodel</genmodel>
  <uriMappings>
    <property>
      <name>platform:/plugin/some.other.model/</name> <!-- (1)! -->
      <value>${project.baseUri}../other/</value> <!-- (2)! -->
    </property>
  </uriMappings>
</configuration>
```

1.  The source URI. Ending in `/`, it maps every URI under it, so this one entry covers
    `platform:/plugin/some.other.model/model/Other.genmodel` and its `.ecore` alike.
2.  The target, written as a URI. `${project.baseUri}` is the project directory as a `file:` URI, ending in `/`.

- **Each mapping is a `<property>`**, with the source URI as its `<name>` and the target as its `<value>`. A URI
  cannot be an XML element name, so the `<source>target</source>` form a `Map` parameter would take is not
  available.
- **Write the target as a URI.** A bare path works on Unix but not on Windows, where `C:` reads as a URI scheme.
- **EMF's own models need no mapping.** References to `platform:/plugin/org.eclipse.emf.ecore/model/Ecore.genmodel`
  (and `Ecore.ecore`) resolve to the copies inside the EMF jar that ModelForge carries.

## Workspace paths: `platform:/resource/`

A path that starts with a project name, such as `/my.project/templates`, is a workspace path, which EMF reads as
`platform:/resource/my.project/templates`. Map the project to its directory:

```xml
<uriMappings>
  <property>
    <name>platform:/resource/my.project/</name>
    <value>file:${project.basedir}/</value>
  </property>
</uriMappings>
```

[Customize code with templates](dynamic-templates.md) uses this for a genmodel's `templateDirectory`.

`uriMappings` is a parameter of `generate` only: genmodels generated with
[`generate-all`](several-genmodels.md) must resolve on their own.
