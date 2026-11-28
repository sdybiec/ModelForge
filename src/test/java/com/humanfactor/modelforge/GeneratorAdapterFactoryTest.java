package com.humanfactor.modelforge;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;


/**
 * The code-generation engine generates through generator adapter factories its caller names, in place of EMF's own
 * ({@code generatorAdapterFactories}), loading them from jars or class directories the caller names
 * ({@code generatorClasspath}).
 *
 * <p>This is how precompiled custom templates reach a build: a factory whose adapters name different precompiled
 * classes. (A genmodel's dynamic templates are the other route, which the engine compiles itself; see
 * {@code DynamicTemplatesTest}.)
 *
 * <p>The factories here are compiled from source into a directory of their own, which is on no class path but the one
 * passed in {@code generatorClasspath}. A run that finds them proves that route, and a run that does not name the
 * directory proves nothing else supplies them. Each factory extends EMF's and also writes a marker file naming how it
 * was created, so the test can see both that EMF's generation still happened and which factory did it.
 */
public class GeneratorAdapterFactoryTest extends GenerationTestBase {

	private static final String FACTORY = "com.example.codegen.factories.MarkingGeneratorAdapterFactory";
	private static final String DESCRIBED = "com.example.codegen.factories.DescribedGeneratorAdapterFactory";
	private static final String MARKER = "MARKED-BY-FACTORY.txt";

	private static final String FACTORY_SOURCE = String.join("\n",
			"package com.example.codegen.factories;",
			"",
			"import java.nio.charset.StandardCharsets;",
			"import java.nio.file.Files;",
			"import java.nio.file.Paths;",
			"import org.eclipse.emf.codegen.ecore.genmodel.GenModel;",
			"import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapter;",
			"import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory;",
			"import org.eclipse.emf.common.notify.Adapter;",
			"import org.eclipse.emf.common.util.Diagnostic;",
			"import org.eclipse.emf.common.util.Monitor;",
			"import org.eclipse.emf.common.util.URI;",
			"import org.eclipse.emf.ecore.resource.URIConverter;",
			"",
			"/** EMF's factory, whose model adapter also writes a marker saying how the factory was created. */",
			"public class MarkingGeneratorAdapterFactory extends GenModelGeneratorAdapterFactory {",
			"  private final String createdBy;",
			"  public MarkingGeneratorAdapterFactory() { this(\"constructor\"); }",
			"  protected MarkingGeneratorAdapterFactory(String createdBy) { this.createdBy = createdBy; }",
			"  @Override public Adapter createGenModelAdapter() {",
			"    if (genModelGeneratorAdapter == null) {",
			"      genModelGeneratorAdapter = new GenModelGeneratorAdapter(this) {",
			"        @Override protected Diagnostic generateModel(Object object, Monitor monitor) {",
			"          Diagnostic result = super.generateModel(object, monitor);",
			"          GenModel genModel = (GenModel) object;",
			"          URI marker = URIConverter.INSTANCE.normalize(URI.createPlatformResourceURI(",
			"              genModel.getModelDirectory() + \"/" + MARKER + "\", true));",
			"          try {",
			"            Files.write(Paths.get(marker.toFileString()), createdBy.getBytes(StandardCharsets.UTF_8));",
			"          } catch (java.io.IOException e) {",
			"            throw new IllegalStateException(e);",
			"          }",
			"          return result;",
			"        }",
			"      };",
			"    }",
			"    return genModelGeneratorAdapter;",
			"  }",
			"}",
			"");

	private static final String DESCRIBED_SOURCE = String.join("\n",
			"package com.example.codegen.factories;",
			"",
			"import org.eclipse.emf.codegen.ecore.generator.GeneratorAdapterFactory;",
			"",
			"/** Created through its DESCRIPTOR, which the engine prefers to the constructor. */",
			"public class DescribedGeneratorAdapterFactory extends MarkingGeneratorAdapterFactory {",
			"  public static final GeneratorAdapterFactory.Descriptor DESCRIPTOR =",
			"      () -> new MarkingGeneratorAdapterFactory(\"descriptor\") { };",
			"  public DescribedGeneratorAdapterFactory() { super(\"constructor of the described factory\"); }",
			"}",
			"");

	private Path genmodel;
	private Path factoryClasses;

	@Override
	protected void setUp() throws Exception {
		super.setUp();
		Path modelDir = work.resolve("model");
		Files.createDirectories(modelDir);
		copyResource("fixtures/library/library.ecore", modelDir.resolve("library.ecore"));
		copyResource("fixtures/library/library.genmodel", modelDir.resolve("library.genmodel"));
		genmodel = modelDir.resolve("library.genmodel");

		if (InProcessBuild.compilerAvailable()) {
			Path sources = work.resolve("factory-src/com/example/codegen/factories");
			Files.createDirectories(sources);
			Files.write(sources.resolve("MarkingGeneratorAdapterFactory.java"),
					FACTORY_SOURCE.getBytes(StandardCharsets.UTF_8));
			Files.write(sources.resolve("DescribedGeneratorAdapterFactory.java"),
					DESCRIBED_SOURCE.getBytes(StandardCharsets.UTF_8));
			factoryClasses = work.resolve("factory-classes");
			InProcessBuild.Result build = InProcessBuild.compile(work.resolve("factory-src"), factoryClasses);
			assertTrue("the test's factories must compile; diagnostics:\n" + build.diagnostics, build.success);
		}
	}

	public void testANamedFactoryOnTheGeneratorClasspathGeneratesInPlaceOfEmfs() throws Exception {
		if (skipWithoutCompiler()) {
			return;
		}
		Path out = generate("named", Collections.singletonList(FACTORY),
				Collections.singletonList(factoryClasses.toString()));
		assertEquals("the named factory generated, created through its constructor", "constructor", marker(out));
		assertTrue("and, extending EMF's, it still generated the model code",
				Files.isRegularFile(findGenerated(out, "Library.java")));
	}

	public void testAPublicStaticDescriptorIsPreferredToTheConstructor() throws Exception {
		if (skipWithoutCompiler()) {
			return;
		}
		Path out = generate("described", Collections.singletonList(DESCRIBED),
				Collections.singletonList(factoryClasses.toString()));
		assertEquals("descriptor", marker(out));
	}

	public void testWithoutNamedFactoriesEmfsOwnGenerates() throws Exception {
		Path out = generate("default", null, null);
		assertTrue("EMF's factory generated the model code", Files.isRegularFile(findGenerated(out, "Library.java")));
		assertFalse("and no other factory ran", Files.exists(out.resolve(MARKER)));
	}

	public void testAFactoryNotOnTheGeneratorClasspathIsReportedWithBothRemedies() throws Exception {
		try {
			generate("missing", Collections.singletonList(FACTORY), null);
			fail("a factory that is on no class path the engine reads must not be silently skipped");
		} catch (GenerationException expected) {
			String message = expected.getMessage();
			assertTrue(message, message.contains(FACTORY));
			assertTrue(message, message.contains("dependency of the plugin"));
			assertTrue(message, message.contains("generatorClasspath"));
		}
	}

	public void testAClassThatIsNotAFactoryIsRefused() throws Exception {
		try {
			generate("not-a-factory", Collections.singletonList("java.lang.String"), null);
			fail("a class that is not a generator adapter factory must be refused");
		} catch (GenerationException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("java.lang.String is not a"));
		}
	}

	public void testAGeneratorClasspathElementThatDoesNotExistIsRefused() throws Exception {
		Path missing = work.resolve("no-such-classes");
		try {
			generate("missing-classpath", Collections.singletonList(FACTORY), Arrays.asList(missing.toString()));
			fail("a classpath element that does not exist is a typo, not an empty directory");
		} catch (GenerationException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("no-such-classes"));
		}
	}

	// -------------------------------------------------------------------------------------------------------------

	private Path generate(String name, List<String> factories, List<String> classpath) throws Exception {
		Path out = work.resolve("gen-" + name);
		Map<String, String> outputs = new TreeMap<String, String>();
		outputs.put(GenerationEngine.MODEL, out.toString());
		GenerationEngine.run(genmodel.toString(), outputs, true, null, factories, classpath);
		return out;
	}

	private static String marker(Path out) throws Exception {
		Path marker = out.resolve(MARKER);
		assertTrue("the named factory's adapter ran and wrote " + marker, Files.isRegularFile(marker));
		return new String(Files.readAllBytes(marker), StandardCharsets.UTF_8);
	}

	private static Path findGenerated(Path out, String simpleName) throws Exception {
		for (Path java : InProcessBuild.javaFilesUnder(out)) {
			if (java.getFileName().toString().equals(simpleName)) {
				return java;
			}
		}
		return out.resolve("missing-" + simpleName);
	}

	private static boolean skipWithoutCompiler() {
		if (!InProcessBuild.compilerAvailable()) {
			System.out.println("SKIP GeneratorAdapterFactoryTest: no system Java compiler (JRE runtime)");
			return true;
		}
		return false;
	}

	private void copyResource(String resource, Path target) throws Exception {
		try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
			assertNotNull("fixture resource on the classpath: " + resource, in);
			Files.copy(in, target);
		}
	}
}
