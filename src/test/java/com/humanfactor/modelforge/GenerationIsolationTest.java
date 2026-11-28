package com.humanfactor.modelforge;

import java.io.InputStream;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;



/**
 * <b>Codegen isolation</b>. It runs the real EMF code-generation engine ({@link GenerationEngine}) directly on
 * a genmodel and asserts the two things the recent generated-code defects were about — that the generated Java
 * <b>compiles</b>, and that the generated OSGi <b>bundle identity is derived correctly from the genmodel</b>
 * ({@code Bundle-SymbolicName} / {@code Automatic-Module-Name} from {@code modelPluginID}, and the BREE from
 * {@code complianceLevel}). Fast and hermetic: it localizes a codegen regression to the generator itself,
 * without a Maven fork.
 *
 * <p>Fixture: the Library 1.0.0 model (a complete, self-contained single-package genmodel that really
 * generates Java), copied to a temp dir and re-stamped with a <i>collision-free, versioned</i> plugin id /
 * base package ({@code com.example.codegen.library100}) and a known {@code complianceLevel} (8.0). Re-stamping
 * rather than authoring a genmodel by hand keeps the fixture a real EMF genmodel while making the generated
 * package name and the expected manifest identity fully controlled.
 */
public class GenerationIsolationTest extends GenerationTestBase {

	private static final String PLUGIN_ID = "com.example.codegen.library100";
	private static final String NS_URI = "http://www.humanfactor.com/Library/1.0.0";

	public void testCodegenProducesVersionedPackageThatCompilesWithCorrectBundleIdentity() throws Exception {
		if (!InProcessBuild.compilerAvailable()) {
			System.out.println("SKIP GenerationIsolationTest: no system Java compiler (JRE runtime)");
			return;
		}

		// 1. Materialize the fixture: the Library 1.0.0 ecore + genmodel, re-stamped to a collision-free
		//    versioned plugin id / base package and a known compliance level (5.0 -> 8.0 => BREE JavaSE-1.8).
		Path modelDir = work.resolve("model");
		Files.createDirectories(modelDir);
		copyResource("fixtures/library/library.ecore", modelDir.resolve("library.ecore"));
		String genmodel = readResource("fixtures/library/library.genmodel")
				.replace("modelPluginID=\"org.example.library\"",
						"modelPluginID=\"" + PLUGIN_ID + "\"")
				.replace("basePackage=\"org.example.library\"",
						"basePackage=\"" + PLUGIN_ID + "\"")
				.replace("complianceLevel=\"5.0\"", "complianceLevel=\"8.0\"");
		Path genmodelFile = modelDir.resolve("library.genmodel");
		Files.write(genmodelFile, genmodel.getBytes(StandardCharsets.UTF_8));

		// 2. Run the real EMF code generator (MODEL project type) into a fresh output dir.
		Path out = work.resolve("gen");
		Map<String, String> outputs = new TreeMap<String, String>();
		outputs.put(GenerationEngine.MODEL, out.toString());
		GenerationEngine.run(genmodelFile.toString(), outputs, true, null);

		// 3. Versioned package: the generated Java lands under the re-stamped base package, and the model
		//    classes are present.
		String pkgPath = PLUGIN_ID.replace('.', '/');
		List<Path> javaFiles = InProcessBuild.javaFilesUnder(out);
		assertFalse("codegen produced Java sources", javaFiles.isEmpty());
		for (Path java : javaFiles) {
			assertTrue("every generated source is under the versioned base package " + PLUGIN_ID + " (was " + java
					+ ")", java.toString().replace('\\', '/').contains("/" + pkgPath + "/"));
		}
		assertGeneratedClassPresent(javaFiles, "Library.java");
		assertGeneratedClassPresent(javaFiles, "Book.java");
		assertGeneratedClassPresent(javaFiles, "Writer.java");
		assertGeneratedClassPresent(javaFiles, "LibraryPackage.java");
		assertGeneratedClassPresent(javaFiles, "LibraryFactory.java");

		// 4. Compile the generated Java in-process — the layer that catches @Override/compliance, stale-import,
		//    and split-package defects in the generated model code.
		Path classes = work.resolve("classes");
		InProcessBuild.Result build = InProcessBuild.compile(out, classes);
		assertTrue("the EMF-generated model code must compile in-process; diagnostics:\n" + build.diagnostics,
				build.success);
		// And it is loadable: the generated package interface resolves and reports the model's nsURI. Derive
		// its FQN from where codegen actually placed it (basePackage + the ecore package name).
		String libraryPackageFqn = fqnOf(out, javaFiles, "LibraryPackage.java");
		assertTrue("the generated package interface is under the versioned base package",
				libraryPackageFqn.startsWith(PLUGIN_ID + "."));
		try (URLClassLoader loader = InProcessBuild.loaderOver(classes)) {
			Class<?> pkg = loader.loadClass(libraryPackageFqn);
			Object nsURI = pkg.getField("eNS_URI").get(null);
			assertEquals("the generated package carries the model nsURI", NS_URI, nsURI);
		}

		// 5. Bundle identity is derived from the genmodel: BSN / Automatic-Module-Name from modelPluginID, and
		//    the BREE from complianceLevel (8.0 -> JavaSE-1.8). This is the exact surface of the recent
		//    legacy-manifest identity + execution-environment defects.
		Path manifest = out.resolve("META-INF/MANIFEST.MF");
		assertTrue("codegen wrote the bundle manifest", Files.exists(manifest));
		String mf = new String(Files.readAllBytes(manifest), StandardCharsets.UTF_8);
		assertTrue("Bundle-SymbolicName is the genmodel modelPluginID (was:\n" + mf + ")",
				mf.contains("Bundle-SymbolicName: " + PLUGIN_ID));
		assertTrue("Automatic-Module-Name is the genmodel modelPluginID",
				mf.contains("Automatic-Module-Name: " + PLUGIN_ID));
		assertTrue("BREE is derived from complianceLevel 8.0 (JavaSE-1.8); manifest was:\n" + mf,
				mf.contains("Bundle-RequiredExecutionEnvironment: JavaSE-1.8"));

		// 6. The plugin.xml registers the generated package under the model's nsURI.
		Path pluginXml = out.resolve("plugin.xml");
		assertTrue("codegen wrote plugin.xml", Files.exists(pluginXml));
		String plugin = new String(Files.readAllBytes(pluginXml), StandardCharsets.UTF_8);
		assertTrue("plugin.xml registers the generated_package for the model nsURI; was:\n" + plugin,
				plugin.contains("org.eclipse.emf.ecore.generated_package") && plugin.contains(NS_URI));
	}

	/** The fully-qualified class name of a generated source, from its path relative to the output root. */
	private static String fqnOf(Path outputRoot, List<Path> javaFiles, String simpleFileName) {
		for (Path java : javaFiles) {
			if (java.getFileName().toString().equals(simpleFileName)) {
				String rel = outputRoot.relativize(java).toString().replace('\\', '/');
				return rel.substring(0, rel.length() - ".java".length()).replace('/', '.');
			}
		}
		throw new AssertionError("no generated " + simpleFileName + " to derive an FQN from");
	}

	private static void assertGeneratedClassPresent(List<Path> javaFiles, String simpleFileName) {
		List<String> names = javaFiles.stream().map(p -> p.getFileName().toString()).collect(Collectors.toList());
		assertTrue("codegen produced " + simpleFileName + " (generated: " + names + ")",
				names.contains(simpleFileName));
	}

	private void copyResource(String resource, Path target) throws Exception {
		try (InputStream in = openResource(resource)) {
			Files.copy(in, target);
		}
	}

	private String readResource(String resource) throws Exception {
		try (InputStream in = openResource(resource)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private InputStream openResource(String resource) {
		InputStream in = getClass().getClassLoader().getResourceAsStream(resource);
		assertNotNull("fixture resource on the classpath: " + resource, in);
		return in;
	}
}
