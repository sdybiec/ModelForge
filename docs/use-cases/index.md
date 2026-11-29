# Use cases

Each page here is one thing you might want ModelForge to do, with the configuration that does it. The main ones
take their configuration from the [examples](../getting-started/examples.md), which CI builds and tests on every
change. Not sure where to start? Follow the tree from the top.

```mermaid
flowchart TD
  start(["You have a .genmodel"]) --> many{"One genmodel,<br/>or several?"}
  many -- "several, e.g. one per<br/>model version" --> all["Generate several genmodels<br/><code>generate-all</code>"]
  many -- one --> types{"Model code only,<br/>or edit / editor too?"}
  types -- "edit, editor or tests,<br/>each in its own module" --> split["Split model, edit<br/>and editor modules"]
  types -- "model only" --> edits{"Will you hand-edit<br/>generated methods?"}
  edits -- no --> target["Generate into target/<br/>(the default)"]
  edits -- "yes" --> src["Generate into src/main/java;<br/>JMerge keeps @generated NOT"]

  click all "several-genmodels/" "Generate several genmodels"
  click split "split-modules/" "Split model, edit and editor modules"
  click target "where-generated-code-lives/" "Generated sources or checked-in code"
  click src "where-generated-code-lives/" "Generated sources or checked-in code"
```

Then add what your model needs:

| If… | See |
|---|---|
| the genmodel refers to another model by `platform:/plugin/…` or `platform:/resource/…` | [Resolve platform:/ references](platform-uris.md) |
| the genmodel sets `dynamicTemplates` and a `templateDirectory` | [Customize code with templates](dynamic-templates.md) |
| your templates ship as a library, or you change the generator itself | [Plug in your own generator](custom-generators.md) |
| you work on the project in Eclipse | [Work in Eclipse (m2e)](eclipse-m2e.md) |
| you generate from a program, a test or another build tool, not Maven | [Call the engine from code](library.md) |
| you used Cambium's `emf-codegen-maven-plugin` | [Migrate from emf-codegen-maven-plugin](migrating.md) |
