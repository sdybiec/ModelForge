# Call the engine from code

The engine the plugin runs is published on its own as a plain jar, `com.humanfactor.modelforge:modelforge-core`,
with the EMF codegen runtime as its dependencies and no Maven API. Use it to generate from a program, a test, or
another build tool. To add it to a build, see [Install](../getting-started/installation.md#2-add-the-registry-and-modelforge),
the *engine as a library* tab.

```java
Map<String, String> outputs = Map.of(GenerationEngine.MODEL, "target/generated-sources/emf"); // (1)!
List<String> written = GenerationEngine.run("model/MyModel.genmodel", outputs, true, null); // (2)!
```

1.  One entry per project type to generate, from `GenerationEngine.MODEL`, `EDIT`, `EDITOR` and `TESTS`, to the
    directory its code goes to.
2.  The genmodel, the outputs, `forceOverwrite`, and extra URI mappings (`null` for none). It returns the paths of
    the files it wrote, and throws `GenerationException` on any error diagnostic.

## Keep EMF's global state out of a long-lived JVM

`GenerationEngine.run` changes EMF's process-wide state (the URI map, the package registries), as the EMF generator
always does. In a short-lived process that does not matter. In a long-lived one, such as a build daemon, an IDE or
a test JVM that generates several models, call `IsolatedGeneration.run` instead, with a `URLClassLoader` whose jars
hold `modelforge-core` and EMF: it runs the engine in a fresh class loader and discards it afterwards.

This is what the Maven plugin does on every run; [How it works](../concepts/index.md#class-loader-isolation-the-subtle-part)
explains why.
