# Generated sources or checked-in code

ModelForge can put the generated code in either of two places, and the choice decides whether you can customize it.

| | `target/generated-sources` (the default) | `src/main/java` |
|---|---|---|
| In version control | no: rebuilt from the model on every clean build | yes |
| Hand edits to generated methods | lost on the next generation | kept, when marked `@generated NOT` |
| Source folder | added for you | already one |
| Good for | a model used as it is generated | a model whose generated code you extend |

## In `target/generated-sources`: the model is the source

The default, and what [your first generation](../getting-started/first-generation.md) did: the code is generated
under `target/generated-sources/emf` and compiled from there. Nothing generated is committed; the `.genmodel` and
`.ecore` are the source.

Add behaviour around the generated code rather than in it: a hand-written class that uses the generated API, or
EMF's own extension points such as a custom `ResourceFactory`.

## In `src/main/java`: generate once, then evolve the code

Point `outputDirectory` at the source tree and stop ModelForge adding it as a source folder (it already is one).
This is the [`library-checked-in`](../../examples/library-checked-in/) example:

<!-- example: examples/library-checked-in/pom.xml#plugin -->
```xml
<plugin>
  <groupId>com.humanfactor.modelforge</groupId>
  <artifactId>modelforge-maven-plugin</artifactId>
  <version>1.0.5</version>
  <executions>
    <execution>
      <goals><goal>generate</goal></goals>
      <configuration>
        <genmodel>${project.basedir}/model/library.genmodel</genmodel>
        <outputDirectory>${project.basedir}/src/main/java</outputDirectory>
        <addCompileSourceRoot>false</addCompileSourceRoot>
      </configuration>
    </execution>
  </executions>
</plugin>
```

Commit the generated code. From then on each regeneration is **merged** into your files by JMerge, member by
member, according to each member's `@generated` tag. In the example's
[`BookImpl`](../../examples/library-checked-in/src/main/java/org/example/library/impl/BookImpl.java):

```java
/**
 * <!-- begin-user-doc -->
 * A book with no title reads as "(untitled)". A hand edit: marked {@code @generated NOT}, so JMerge keeps it
 * when the model is generated again.
 * <!-- end-user-doc -->
 * @generated NOT
 */
@Override
public String getTitle() { // (1)!
    return title == null ? "(untitled)" : title;
}

/**
 * <!-- begin-user-doc -->
 * <!-- end-user-doc -->
 * @generated
 */
@Override
public void setTitle(String newTitle) { // (2)!
    String oldTitle = title;
    title = newTitle;
    if (eNotificationRequired())
        eNotify(new ENotificationImpl(this, Notification.SET, LibraryPackage.BOOK__TITLE, oldTitle, title));
}
```

1.  `@generated NOT`: yours. JMerge leaves the method exactly as you wrote it.
2.  Still `@generated`: the generator's. Any change you make here is replaced by the generated body the next time
    the model is generated.

### Proven on every change

CI regenerates the example in place (`-Demf.checkStaleness=false`, so it runs although the code is newer than the
model), runs its test, which expects an untitled book to read `(untitled)`, and then checks that `src/main/java` is
exactly as committed:

```console
[INFO] Generating EMF model code from library.genmodel for [MODEL] into [.../library-checked-in/src/main/java]
[INFO] Generated 0 file(s).
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
```

`Generated 0 file(s)`: the merge produced what was already there, so nothing was written. Take the `NOT` away and
the same run restores the generated body, writes one file, and the test fails:

```console
[INFO] Generated 1 file(s).
[ERROR]   HandEditTest.aBookWithNoTitleIsUntitled:16 expected: <(untitled)> but was: <null>
```

!!! tip "Mark it before you change it"
    Change `@generated` to `@generated NOT` **in the same edit** as the method body. A forgotten tag is not an
    error: the build succeeds and the next regeneration quietly restores the generated body.

!!! note "When regeneration runs"
    The [staleness check](../concepts/index.md#staleness-check) compares the generated files with the `.genmodel`
    and `.ecore`. Editing generated code makes it newer than the model, so a build after your edit does not
    regenerate; a change to the model does. To merge on demand, run with `-Demf.checkStaleness=false`.

Members you add yourself (a new method or field with no `@generated` tag) are kept too. Text between
`<!-- begin-user-doc -->` and `<!-- end-user-doc -->` in a generated Javadoc is kept as well, so you can document a
member without taking it over.

!!! tip "Keep Eclipse's plug-in files out of `src/main/java`"
    A genmodel with a `modelPluginID` also generates `plugin.xml`, `plugin.properties`, `build.properties` and
    `META-INF/MANIFEST.MF` into the output directory. The example's genmodel sets none, so only Java is generated.

## Moving from one to the other

From `target` to `src/main/java`: set the two parameters above, build once, and commit what was generated.

From `src/main/java` to `target`: keep any `@generated NOT` members somewhere else first (a subclass, or a
hand-written helper), then delete the generated files from `src/main/java` and remove the two parameters.
