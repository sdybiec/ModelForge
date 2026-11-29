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

## The docs site

This site is built from `docs/`, plus the top-level `CHANGELOG.md` and `RELEASING.md`, with
[MkDocs](https://www.mkdocs.org/) and [Material for MkDocs](https://squidfunk.github.io/mkdocs-material/):

```bash
pip install -r tools/docs/requirements.txt
mkdocs serve        # live preview at http://127.0.0.1:8000
```

The build is strict: a broken link, a missing `#anchor`, a page left out of the nav, or a ModelForge version that
is not the latest release in the changelog fails it. The **Docs** workflow runs it on every pull request and
publishes the site to GitHub Pages from `main`.

## License

[Eclipse Public License 2.0](../../LICENSE). ModelForge runs the Eclipse EMF code generator; Eclipse and EMF are
trademarks of the Eclipse Foundation, and ModelForge is not affiliated with or endorsed by it.
