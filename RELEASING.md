# Releasing ModelForge

The version has a single source of truth, `release.version` in `pom.xml`; the project is
`${revision}`, which is `${release.version}-SNAPSHOT` for development builds and `${release.version}` under
the `release` profile. flatten-maven-plugin resolves it in the published POM.

ModelForge publishes three artifacts, `modelforge-parent`, `modelforge-core` and `modelforge-maven-plugin`, all
at the same version, to this repository's **GitHub Packages** Maven registry
(`https://maven.pkg.github.com/sdybiec/ModelForge`, server id `github`). GitHub Packages needs no GPG
signature, and its release versions are **immutable**: a version, once published, cannot be published again.
They can also be published to **Maven Central**, signed and with javadoc jars, where anyone can resolve them with
no registry and no token; see [Publish to Maven Central](#publish-to-maven-central).

## Cut a release

1. **Green `main`.** CI passes on Linux and Windows.
2. **Set the version** (if `release.version` is not already the one to release):
   `mvn versions:set-property -Dproperty=release.version -DnewVersion=X.Y.Z -DgenerateBackupPoms=false`.
3. **Update the changelog and the docs.** Give the version's section its date, add a fresh empty `[Unreleased]`,
   and fix the compare links at the bottom. Then set the ModelForge `<version>` shown in `README.md` and `docs/`,
   and the `<modelforge.version>` property in each `examples/**/pom.xml`, to `X.Y.Z`: the **Docs** check fails
   while any of them names another version than the newest dated one in the changelog. Commit.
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
5b. **Maven Central** (once set up). Run **Publish to Maven Central** on the release's tag `vX.Y.Z`, then
   publish the validated deployment in the Central Portal; see [Publish to Maven Central](#publish-to-maven-central).
6. **Back to development.** Bump `release.version` to the next version and commit, so development builds
   stop reusing the released number.
7. **Re-record the docs' terminal recording**, which shows the plugin version it ran with:
   `tools/docs/recording/record.sh` (see [Building](docs/project/building.md#the-terminal-recording)), then commit
   `docs/assets/casts/generation-run.cast`. It needs the new release resolvable, so it comes after publishing.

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

## Publish to Maven Central

ModelForge's groupId is `com.humanfactor.modelforge`, so Central publishes it under the **`com.humanfactor`**
namespace. Publishing goes through the Central Portal (<https://central.sonatype.com>) with
`central-publishing-maven-plugin`, from the `central` profile, which adds javadoc jars and GPG signatures. Central
versions are **permanent**: a published version can never be changed or deleted.

### One-time setup

1. **Portal account.** Sign in at <https://central.sonatype.com> (a GitHub login works).
2. **Verify the namespace.** Publishing → Namespaces → *Add Namespace* → `com.humanfactor`. The Portal shows a
   verification key; add it as a DNS **TXT** record on `humanfactor.com`, then click *Verify*. Until it shows as
   verified, every upload is rejected.
3. **User token.** Account → *Generate User Token*. Save its username and password as repository secrets
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD` (Settings → Secrets and variables → Actions, or
   `gh secret set NAME`). It is not your Portal login.
4. **Signing key.** Generate a key with a passphrase, publish its public half to a keyserver Central reads, and
   save the private half and the passphrase as secrets `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`:
   ```sh
   gpg --full-generate-key                                   # RSA 4096 (or ed25519), with a passphrase
   gpg --list-secret-keys --keyid-format long                # note the key id
   gpg --keyserver keyserver.ubuntu.com --send-keys KEY_ID   # Central checks this server
   gpg --armor --export-secret-keys KEY_ID | gh secret set GPG_PRIVATE_KEY --repo sdybiec/ModelForge
   gh secret set GPG_PASSPHRASE --repo sdybiec/ModelForge    # prompts for the passphrase
   ```
   Keep a backup of the key: every release is signed with it.

The workflow checks all four secrets first and names any that are missing.

### Each release

1. Publish the release to GitHub Packages and create its GitHub release as above. The tag's commit must contain
   this workflow and the `central` profile, so the first release Central can get is the first one cut after they
   were added.
2. Run **Publish to Maven Central** on the release's **tag**: Actions → Publish to Maven Central → Run workflow,
   and under *Use workflow from* pick Tags → `vX.Y.Z` (or `gh workflow run central.yml --ref vX.Y.Z`). Leave the
   version blank: the tagged commit's `release.version` is the released version, so Central gets exactly the
   commit GitHub Packages got, whenever you run it, even after `main` has moved on. (Do not enter an older
   version on a newer commit: Central would keep newer code under it, permanently.) With *auto_publish* off (the
   default), the deployment is
   uploaded and validated, then waits: open <https://central.sonatype.com/publishing/deployments>, check
   *ModelForge X.Y.Z*, and click **Publish**. With it on, it is published as soon as it validates.
3. It reaches `repo1.maven.org` within about 30 minutes of publishing, and search a little later. A re-run for a
   version already on Central skips instead of failing.

To check the whole bundle without uploading, build it locally with your key:
`MAVEN_GPG_PASSPHRASE=… mvn -Prelease,central -DskipTests -DskipUpload=true deploy`. It writes
`target/central-publishing/central-bundle.zip`: for each artifact its POM, jar, sources and javadoc jars, each
signed (`.asc`) and checksummed.

After the first Central release, update [Install](docs/getting-started/installation.md) and the README: Central needs
no `<repository>` and no token.

## Publish from a workstation

With a `<server id="github">` in `settings.xml` (username: your GitHub login; password: a token with
`write:packages`): `mvn -Prelease deploy`.
