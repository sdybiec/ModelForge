# Releasing ModelForge

The version has a single source of truth, `release.version` in `pom.xml`; the project is
`${revision}`, which is `${release.version}-SNAPSHOT` for development builds and `${release.version}` under
the `release` profile. flatten-maven-plugin resolves it in the published POM.

ModelForge publishes three artifacts, `modelforge-parent`, `modelforge-core` and `modelforge-maven-plugin`, all
at the same version, to this repository's **GitHub Packages** Maven registry
(`https://maven.pkg.github.com/sdybiec/ModelForge`, server id `github`). GitHub Packages needs no GPG
signature, and its release versions are **immutable**: a version, once published, cannot be published again.

## Cut a release

1. **Green `main`.** CI passes on Linux and Windows.
2. **Set the version** (if `release.version` is not already the one to release):
   `mvn versions:set-property -Dproperty=release.version -DnewVersion=X.Y.Z -DgenerateBackupPoms=false`.
3. **Update the changelog.** Give the version's section its date, add a fresh empty `[Unreleased]`, and fix
   the compare links at the bottom. Commit.
4. **Publish.** Run the **Release** workflow (Actions → Release → Run workflow) on `main`. Leave its version
   blank to release the pom's `release.version`; an override must be plain `X.Y.Z`, with no leading `v`, and
   anything else is refused before publishing. It builds with
   `-Prelease` and deploys `X.Y.Z` with the workflow's `GITHUB_TOKEN`. It checks each of the three artifacts
   first: a run for a version that is already published skips the deploy instead of failing, and a re-run
   after a partial publish deploys only the artifacts that are still missing.
5. **GitHub release.** Create a release with tag `vX.Y.Z` on the released commit and the changelog section
   as its notes: on GitHub, Releases → Draft a new release, type `vX.Y.Z` and choose "Create new tag on
   publish", target the released commit, paste the changelog section, publish. Publishing runs two workflows:
   **Release assets** builds the tag and attaches `modelforge-core-X.Y.Z.jar`, `modelforge-maven-plugin-X.Y.Z.jar`
   and their sources jars to the release (GitHub itself adds only the source archives), and the tag push runs
   the **Release** workflow, which skips: the version exists. To attach the jars to an existing release, run
   **Release assets** by hand from `main` with that release's tag.
6. **Back to development.** Bump `release.version` to the next version and commit, so development builds
   stop reusing the released number.

## Bump EMF

The EMF train (the `emf.*` properties) and the Eclipse platform under it (the pinned block in the root `pom.xml`'s
`<dependencyManagement>`) move together, because the platform pins are the versions the train's ranges resolved
to.

1. **Bump the train.** Set every `emf.*` property to the new release's versions, never one in isolation.
2. **Let the ranges resolve.** Delete the pinned platform block (from its "The rest of the Eclipse platform tree"
   comment to the last pinned entry), and set `eclipse.runtime.version` / `eclipse.resources.version` to the
   new Eclipse release's bundles. Then list what resolves:
   `mvn -pl modelforge-maven-plugin -am install -DskipTests && mvn -pl modelforge-maven-plugin dependency:list -DincludeScope=runtime`.
3. **Re-pin.** Put back one entry for each `org.eclipse.platform`, `org.eclipse.jdt`, `org.osgi` and
   `net.java.dev.jna` artifact in that list, at the version listed, sorted.
4. **Check nothing floats.** Resolve into an empty local repository and confirm no range metadata was fetched;
   this prints `0` when every range is pinned:
   ```sh
   mvn -Dmaven.repo.local=/tmp/mf-repo -DskipTests install
   find /tmp/mf-repo -name 'maven-metadata*.xml' \( -path '*/org/eclipse/*' -o -path '*/org/osgi/*' -o -path '*/net/java/*' \) | grep -v /org/eclipse/emf/ | wc -l
   ```
5. **Green.** `mvn verify`, then CI on Linux and Windows.

## Publish from a workstation

With a `<server id="github">` in `settings.xml` (username: your GitHub login; password: a token with
`write:packages`): `mvn -Prelease deploy`.
