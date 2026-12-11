package com.humanfactor.modelforge;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The engine generates a project type that a generator adapter factory adds, beyond EMF's four, when it is named by
 * its full name: EMF's generator is given the name as it is, the adapters write where they decide, and the caller's
 * {@code uriMappings} route that to a directory of its choosing, where the engine finds what was written.
 *
 * <p>The factory is compiled from source, as in {@code GeneratorAdapterFactoryTest}. It extends EMF's, and its model
 * adapter also generates {@code com.example.codegen.ReportProject}: a file in the workspace directory
 * {@code /library.report}, as a generator of a separate plug-in would.
 */
public class CustomProjectTypeTest extends GenerationTestBase {

	private static final String FACTORY = "com.example.codegen.factories.ReportGeneratorAdapterFactory";
	private static final String TYPE = "com.example.codegen.ReportProject";

	private static final String FACTORY_SOURCE = String.join("\n",
			"package com.example.codegen.factories;",
			"",
			"import java.io.OutputStream;",
			"import java.nio.charset.StandardCharsets;",
			"import org.eclipse.emf.codegen.ecore.genmodel.GenModel;",
			"import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapter;",
			"import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory;",
			"import org.eclipse.emf.common.notify.Adapter;",
			"import org.eclipse.emf.common.util.Diagnostic;",
			"import org.eclipse.emf.common.util.Monitor;",
			"import org.eclipse.emf.common.util.URI;",
			"import org.eclipse.emf.ecore.resource.URIConverter;",
			"",
			"/** EMF's factory, whose model adapter also generates a report project. */",
			"public class ReportGeneratorAdapterFactory extends GenModelGeneratorAdapterFactory {",
			"  public static final String TYPE = \"" + TYPE + "\";",
			"  @Override public Adapter createGenModelAdapter() {",
			"    if (genModelGeneratorAdapter == null) {",
			"      genModelGeneratorAdapter = new GenModelGeneratorAdapter(this) {",
			"        @Override public boolean canGenerate(Object object, Object projectType) {",
			"          return TYPE.equals(projectType) || super.canGenerate(object, projectType);",
			"        }",
			"        @Override public Diagnostic doGenerate(Object object, Object projectType, Monitor monitor) {",
			"          if (!TYPE.equals(projectType)) {",
			"            return super.doGenerate(object, projectType, monitor);",
			"          }",
			"          GenModel genModel = (GenModel) object;",
			"          URI report = URI.createPlatformResourceURI(\"/library.report/REPORT.txt\", true);",
			"          try (OutputStream out = URIConverter.INSTANCE.createOutputStream(report)) {",
			"            out.write((\"report on \" + genModel.getModelName()).getBytes(StandardCharsets.UTF_8));",
			"          } catch (java.io.IOException e) {",
			"            throw new IllegalStateException(e);",
			"          }",
			"          return Diagnostic.OK_INSTANCE;",
			"        }",
			"      };",
			"    }",
			"    return genModelGeneratorAdapter;",
			"  }",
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
			Files.write(sources.resolve("ReportGeneratorAdapterFactory.java"),
					FACTORY_SOURCE.getBytes(StandardCharsets.UTF_8));
			factoryClasses = work.resolve("factory-classes");
			InProcessBuild.Result build = InProcessBuild.compile(work.resolve("factory-src"), factoryClasses);
			assertTrue("the test's factory must compile; diagnostics:\n" + build.diagnostics, build.success);
		}
	}

	public void testACustomProjectTypeIsGeneratedWhereTheUriMappingsSendIt() throws Exception {
		if (skipWithoutCompiler()) {
			return;
		}
		Path reportOut = work.resolve("report");
		Map<String, String> outputs = new LinkedHashMap<String, String>();
		outputs.put(TYPE, reportOut.toString());
		List<String> written = run(outputs, reportOut);

		Path report = reportOut.resolve("REPORT.txt");
		assertTrue("the adapter wrote its file under the mapped directory", Files.isRegularFile(report));
		assertEquals("report on Library", new String(Files.readAllBytes(report), StandardCharsets.UTF_8));
		assertEquals("and the engine reports it", Collections.singletonList(report.toString()), written);
		assertFalse("only the custom type was generated, not the model code",
				Files.exists(work.resolve("gen-model")));
	}

	public void testACustomProjectTypeIsGeneratedAfterEmfsTypes() throws Exception {
		if (skipWithoutCompiler()) {
			return;
		}
		Path modelOut = work.resolve("gen-model");
		Path reportOut = work.resolve("report");
		Map<String, String> outputs = new LinkedHashMap<String, String>();
		outputs.put("model", modelOut.toString());
		outputs.put(TYPE, reportOut.toString());
		List<String> written = run(outputs, reportOut);

		assertTrue("the report was generated", Files.isRegularFile(reportOut.resolve("REPORT.txt")));
		assertTrue("and so was the model code, into its own directory",
				written.stream().anyMatch(path -> path.startsWith(modelOut.toString()) && path.endsWith("Library.java")));
	}

	public void testAProjectTypeThatIsNeitherEmfsNorAFullNameIsRefused() throws Exception {
		Map<String, String> outputs = new LinkedHashMap<String, String>();
		outputs.put("REPORT", work.resolve("report").toString());
		try {
			GenerationEngine.run(genmodel.toString(), outputs, true, null);
			fail("a project type that is not one of EMF's four and has no full name is a typo");
		} catch (GenerationException expected) {
			String message = expected.getMessage();
			assertTrue(message, message.contains("'REPORT'"));
			assertTrue(message, message.contains("full name"));
		}
	}

	// -------------------------------------------------------------------------------------------------------------

	private List<String> run(Map<String, String> outputs, Path reportOut) throws Exception {
		Map<String, String> mappings = Collections.singletonMap("platform:/resource/library.report/",
				reportOut.toUri().toString().replaceAll("/?$", "/"));
		return GenerationEngine.run(genmodel.toString(), outputs, true, mappings, Collections.singletonList(FACTORY),
				Collections.singletonList(factoryClasses.toString()));
	}

	private static boolean skipWithoutCompiler() {
		if (!InProcessBuild.compilerAvailable()) {
			System.out.println("SKIP CustomProjectTypeTest: no system Java compiler (JRE runtime)");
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
