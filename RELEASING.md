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
4. **Publish.** Run the **Release** workflow (Actions → Release → Run workflow); it builds with
   `-Prelease` and deploys `X.Y.Z` with the workflow's `GITHUB_TOKEN`. It checks each of the three artifacts
   first: a run for a version that is already published skips the deploy instead of failing, and a re-run
   after a partial publish deploys only the artifacts that are still missing.
5. **GitHub release.** Create a release with tag `vX.Y.Z` on the released commit and the changelog section
   as its notes. (Pushing a `v*` tag also runs the Release workflow, which then skips: the version exists.)
6. **Back to development.** Bump `release.version` to the next version and commit, so development builds
   stop reusing the released number.

## Publish from a workstation

With a `<server id="github">` in `settings.xml` (username: your GitHub login; password: a token with
`write:packages`): `mvn -Prelease deploy`.
