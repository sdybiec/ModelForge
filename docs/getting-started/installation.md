# Install

ModelForge is on **Maven Central**, so Maven finds it with no `<repository>` entry and no token. It publishes two
artifacts, at the same version:

| Artifact | What it is | Add it as |
|----------|------------|-----------|
| `com.humanfactor.modelforge:modelforge-maven-plugin` | the Maven goals | a `<plugin>` |
| `com.humanfactor.modelforge:modelforge-core` | the generation engine as a plain library jar | a `<dependency>` |

You need **JDK 17 or later** and **Maven 3.6.3 or later**.

## 1. Add ModelForge

=== "The Maven plugin"

    ```xml
    <build>
      <plugins>
        <plugin>
          <groupId>com.humanfactor.modelforge</groupId>
          <artifactId>modelforge-maven-plugin</artifactId>
          <version>1.0.5</version>
          <executions>
            <execution>
              <goals><goal>generate</goal></goals>
              <configuration>
                <genmodel>${project.basedir}/model/MyModel.genmodel</genmodel>
              </configuration>
            </execution>
          </executions>
        </plugin>
      </plugins>
    </build>
    ```

    To call goals by prefix from the command line (`mvn modelforge:generate-all`) rather than by full
    coordinates, also add this to `~/.m2/settings.xml`:

    ```xml
    <pluginGroups>
      <pluginGroup>com.humanfactor.modelforge</pluginGroup>
    </pluginGroups>
    ```

=== "The engine as a library"

    ```xml
    <dependencies>
      <dependency>
        <groupId>com.humanfactor.modelforge</groupId>
        <artifactId>modelforge-core</artifactId>
        <version>1.0.5</version>
      </dependency>
    </dependencies>
    ```

    [Call the engine from code](../use-cases/library.md) shows the API.

=== "Without Maven"

    Each [GitHub release](https://github.com/sdybiec/ModelForge/releases) has `modelforge-core-X.Y.Z.jar` and
    `modelforge-maven-plugin-X.Y.Z.jar` attached, with their sources jars. The same jars, with javadoc jars and
    signatures, are on [Maven Central](https://central.sonatype.com/namespace/com.humanfactor.modelforge).

    The core jar holds only ModelForge's own classes: put the EMF 2.43.0 train beside it on the class path
    (`org.eclipse.emf.codegen.ecore 2.43.0` and what it depends on; see the
    [EMF baseline](../reference/emf-baseline.md)).

Both Maven artifacts bring in the EMF generator, which also resolves from Maven Central.

??? note "ModelForge 1.0.0 to 1.0.3: GitHub Packages"

    ModelForge is on Maven Central from **1.0.4**. Earlier versions are only in this repository's
    **GitHub Packages** Maven registry, which needs a token even to read. To use one of them:

    1.  In `~/.m2/settings.xml`, add a server with a GitHub personal access token that has the
        `read:packages` scope. Read it from the environment so the token stays out of the file; in GitHub
        Actions, the workflow's own `GITHUB_TOKEN` works.

        ```xml
        <servers>
          <server>
            <id>github-modelforge</id>
            <username>YOUR_GITHUB_LOGIN</username>
            <password>${env.GITHUB_TOKEN}</password>
          </server>
        </servers>
        ```

    2.  Add the registry, with the same `<id>`. Maven reads plugins and dependencies from separate repository
        lists: the plugin needs it as a `<pluginRepository>`, `modelforge-core` as a `<repository>`.

        ```xml
        <pluginRepositories>
          <pluginRepository>
            <id>github-modelforge</id>
            <url>https://maven.pkg.github.com/sdybiec/ModelForge</url>
          </pluginRepository>
        </pluginRepositories>
        ```

## 2. Declare the EMF runtime your generated code uses

The plugin carries the **generator**, but the **generated code** compiles against the EMF runtime, which your
project declares like any other dependency:

| Generated code | Needs | 2.43.0 train |
|---|---|---|
| `MODEL` (always) | `org.eclipse.emf:org.eclipse.emf.ecore`, `org.eclipse.emf:org.eclipse.emf.common` | 2.40.0, 2.43.0 |
| `MODEL`, when the genmodel's resource type is XMI or XML | `org.eclipse.emf:org.eclipse.emf.ecore.xmi` (the generated `*ResourceImpl` extends `XMIResourceImpl`) | 2.39.0 |
| `EDIT` | `org.eclipse.emf:org.eclipse.emf.edit`, and `org.eclipse.emf:org.eclipse.emf.ecore.edit` if the model refers to Ecore's own classes; also see [what the edit module needs](../use-cases/split-modules.md#what-the-edit-module-needs) | 2.23.0, 2.15.0 |

All are on Maven Central.

```xml
<dependencies>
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
    <artifactId>org.eclipse.emf.ecore.xmi</artifactId>
    <version>2.39.0</version>
  </dependency>
</dependencies>
```

Next: [your first generation](first-generation.md).
