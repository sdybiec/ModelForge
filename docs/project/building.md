# Building ModelForge

JDK 17+ and Maven 3.6.3+:

```bash
mvn verify
```

The build has two modules under the `modelforge-parent` POM:

| Module | What it is |
|---|---|
| `modelforge-core` | the engine, with the tests and their fixtures |
| `modelforge-maven-plugin` | the goals |

Each produces a jar and a sources jar in its `target/`. CI runs the build on Linux and Windows. Releasing is
described in [Releasing](../../RELEASING.md).

## The examples

`examples/` holds four standalone projects that use the plugin ([Examples](../getting-started/examples.md)). They
are not part of the build above. CI's **examples** job installs the plugin from the commit, then builds and tests
every example against it, on Linux and Windows:

```bash
mvn install -DskipTests
version=$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)
mvn -f examples/pom.xml verify -Dmodelforge.version="$version" -Demf.checkStaleness=false
```

On Linux it then checks that nothing under `examples/` changed: `library-checked-in` regenerated its committed code
in place, and its `@generated NOT` edit must have survived with nothing else different.

## The docs site

This site is built from `docs/`, plus `examples/README.md` and the top-level `CHANGELOG.md` and `RELEASING.md`, with
[MkDocs](https://www.mkdocs.org/) and [Material for MkDocs](https://squidfunk.github.io/mkdocs-material/):

```bash
pip install -r tools/docs/requirements.txt
mkdocs serve        # live preview at http://127.0.0.1:8000
```

The build is strict: a broken link, a missing `#anchor`, a page left out of the nav, or a ModelForge version (in the
docs, the README or an example's `modelforge.version`) that is not the latest release in the changelog fails it.
So does a code block that has drifted from the example it shows: a block marked
`<!-- example: examples/<path>#<section> -->` must match the lines between `docs:start <section>` and
`docs:end <section>` in that file. The **Docs** workflow runs it on every pull request and publishes the site to
GitHub Pages from `main`.

### The parameter tables

The tables on the [`generate`](../reference/generate.md) and [`generate-all`](../reference/generate-all.md) pages
are generated from the plugin descriptor, which maven-plugin-plugin writes from the goals' `@Parameter` annotations
and Javadoc. To change a parameter's description, edit its Javadoc in `GenerateMojo` or `GenerateAllMojo`, then:

```bash
mvn -pl modelforge-maven-plugin -am process-classes -DskipTests
python tools/docs/plugin_params.py
```

The tables are committed between `<!-- parameters:start -->` and `<!-- parameters:end -->`, so they read on GitHub
too. The docs build checks them against the descriptor and fails if one is out of date. The **Docs** workflow
builds the descriptor first; a local `mkdocs serve` without one skips that check.

### Mermaid

The diagrams are drawn by Mermaid, which the site serves itself from `docs/assets/vendor/mermaid/` (Material for
MkDocs would otherwise load it from unpkg.com). To upgrade it, set `VERSION` and `INTEGRITY` in
`tools/docs/vendor-mermaid.sh` (`npm view mermaid@<version> dist.integrity`) and run the script, which checks the
download against that hash.

### The terminal recording

The recording on the home page and in [Your first generation](../getting-started/first-generation.md#see-it-run) is
`docs/assets/casts/generation-run.cast`, an [asciinema](https://asciinema.org/) recording that the site plays with
the asciinema player. `tools/docs/recording/record.sh` records it again: it copies `examples/library-basic` to
`/tmp/modelforge-demo`, builds it once so no downloads show, and records `scene.sh` there in a clean environment.
The commands are typed out for the recording; everything they print is real.

```bash
pip install asciinema==2.4.0
tools/docs/recording/record.sh
```

It builds with the ModelForge version the examples name, so re-record after a release, once that version can be
resolved.

## License

[Eclipse Public License 2.0](../../LICENSE). ModelForge runs the Eclipse EMF code generator; Eclipse and EMF are
trademarks of the Eclipse Foundation, and ModelForge is not affiliated with or endorsed by it.
