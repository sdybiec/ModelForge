package com.humanfactor.modelforge;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;


/**
 * Outside Eclipse, the code-generation engine compiles the templates of a genmodel that sets {@code dynamicTemplates},
 * as Eclipse would, and fails any run that writes an empty file.
 *
 * <p><b>Why compile.</b> EMF copies the genmodel's {@code dynamicTemplates} into the generator's options, and those
 * then skip the precompiled template classes. Outside a running Eclipse, {@code JETEmitter} compiles nothing, so
 * each template generates an empty string: empty files, or, generating in place, files JMerge has emptied of every
 * {@code @generated} member, with a successful build (a generated editor of 59,448 bytes came back as 5,825). The
 * engine compiles the templates itself instead, from the genmodel's {@code templateDirectory} first and EMF's own
 * templates after, so the attribute means here what it means in the IDE.
 *
 * <p><b>The checks.</b> With no template directory, the compiled templates are EMF's own, and they must generate
 * exactly what the precompiled classes generate, fresh and in place. A template directory must reach the output,
 * both through an include file and as a whole template. A template that does not compile, and a template directory
 * this build cannot read, must each fail the run before anything is written. ECJ must do the compiling when asked,
 * as it does when Maven runs on a JRE.
 *
 * <p><b>Why the empty-file check as well.</b> A precompiled template class that cannot be loaded produces the same
 * empty string, since EMF's adapters fail quietly when the class is missing. The test provokes that with a factory
 * naming a class that does not exist.
 */
public class DynamicTemplatesTest extends GenerationTestBase {

	private static final String BROKEN_FACTORY = "com.example.codegen.broken.BrokenManifestGeneratorAdapterFactory";

	private static final String BROKEN_FACTORY_SOURCE = String.join("\n",
			"package com.example.codegen.broken;",
			"",
			"import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapter;",
			"import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory;",
			"import org.eclipse.emf.common.notify.Adapter;",
			"",
			"/** EMF's factory, except that the model manifest names a template class that does not exist. */",
			"public class BrokenManifestGeneratorAdapterFactory extends GenModelGeneratorAdapterFactory {",
			"  @Override public Adapter createGenModelAdapter() {",
			"    if (genModelGeneratorAdapter == null) {",
			"      genModelGeneratorAdapter = new GenModelGeneratorAdapter(this) {",
			"        @Override protected JETEmitterDescriptor[] getJETEmitterDescriptors() {",
			"          JETEmitterDescriptor[] descriptors = super.getJETEmitterDescriptors().clone();",
			"          descriptors[MODEL_MANIFEST_MF_ID] =",
			"              new JETEmitterDescriptor(\"model/manifest.mfjet\", \"com.example.codegen.broken.NoSuchTemplate\");",
			"          return descriptors;",
			"        }",
			"      };",
			"    }",
			"    return genModelGeneratorAdapter;",
			"  }",
			"}",
			"");

	/** An include EMF's {@code Class.javajet} looks for, inside the class body. */
	private static final String CLASS_INSERT = "model/Class/insert.javajetinc";

	private static final String MARKER = "compiled from the template directory";

	/** The four project types, so every one of EMF's adapters (model, package, class, enum) runs. */
	private static final String[] ALL_TYPES = {GenerationEngine.MODEL, GenerationEngine.EDIT, GenerationEngine.EDITOR,
			GenerationEngine.TESTS};

	public void testWithoutATemplateDirectoryTheCompiledTemplatesGenerateWhatThePrecompiledOnesDo() throws Exception {
		Path precompiled = work.resolve("precompiled");
		generate(genmodel("plain", false, null), precompiled, ALL_TYPES);
		Map<String, byte[]> expected = tree(precompiled);
		assertTrue("the precompiled templates generated the four projects: " + expected.keySet(), expected.size() > 40);

		Path fresh = work.resolve("fresh");
		generate(genmodel("dynamic", true, null), fresh, ALL_TYPES);
		assertSameTree("compiled into an empty directory", expected, tree(fresh));

		// The destructive case this replaces: dynamic templates over existing output used to empty every file. The
		// control is the precompiled templates in place over the same output, not the fresh output: JMerge's first
		// merge of the model wizard moves a brace whichever templates produced the source.
		generate(genmodel("plain", false, null), precompiled, ALL_TYPES);
		generate(genmodel("dynamic", true, null), fresh, ALL_TYPES);
		assertSameTree("compiled in place, against precompiled in place", tree(precompiled), tree(fresh));
	}

	public void testAnIncludeInTheTemplateDirectoryReachesEveryClass() throws Exception {
		Path templates = templateDirectory(CLASS_INSERT,
				"\t// " + MARKER + ": <%=genClass.getName()%>\n");
		Path out = work.resolve("gen");
		generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
				GenerationEngine.MODEL);
		String library = read(find(out, "LibraryImpl.java"));
		assertTrue(library, library.contains("// " + MARKER + ": Library"));
		assertTrue("the interface takes the insert too",
				read(find(out, "Library.java")).contains("// " + MARKER + ": Library"));
		assertFalse("a file from another template does not",
				read(find(out, "LibraryFactoryImpl.java")).contains(MARKER));
	}

	public void testAWholeTemplateInTheTemplateDirectoryReplacesEMFs() throws Exception {
		Path templates = templateDirectory("model/manifest.mfjet", String.join("\n",
				"<%@ jet package=\"org.eclipse.emf.codegen.ecore.templates.model\" imports=\"org.eclipse.emf.codegen.ecore.genmodel.*\" class=\"ManifestMF\"%>",
				"<%GenModel genModel = (GenModel)argument;%>",
				"Manifest-Version: 1.0",
				"Bundle-SymbolicName: <%=genModel.getModelPluginID()%>",
				"X-Generated-By: the template directory",
				""));
		Path out = work.resolve("gen");
		generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
				GenerationEngine.MODEL);
		String manifest = read(find(out, "MANIFEST.MF"));
		assertEquals("Manifest-Version: 1.0\nBundle-SymbolicName: org.example.library\n"
				+ "X-Generated-By: the template directory\n", manifest.replace("\r\n", "\n"));
		assertTrue("the other templates are still EMF's", read(find(out, "LibraryImpl.java")).length() > 1000);
	}

	public void testATemplateThatDoesNotCompileFailsBeforeAnythingIsWritten() throws Exception {
		Path out = work.resolve("gen");
		generate(genmodel("plain", false, null), out, GenerationEngine.MODEL);
		Map<String, byte[]> before = tree(out);

		Path templates = templateDirectory(CLASS_INSERT, "\tint broken = <%=noSuchVariable%>;\n");
		try {
			generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
					GenerationEngine.MODEL);
			fail("a template whose Java does not compile must fail the run");
		} catch (GenerationException expected) {
			String message = expected.getMessage();
			assertTrue(message, message.contains("model/Class.javajet"));
			assertTrue(message, message.contains("noSuchVariable"));
			assertTrue(message, message.contains("ignoreDynamicTemplates"));
		}
		assertSameTree("the failed run left the output as it was", before, tree(out));

		Files.write(templates.resolve(CLASS_INSERT), "<% int unclosed = 1;\n".getBytes(StandardCharsets.UTF_8));
		try {
			generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
					GenerationEngine.MODEL);
			fail("a template JET cannot parse must fail the run");
		} catch (GenerationException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("model/Class.javajet"));
		}
		assertSameTree("that failed run too", before, tree(out));
	}

	public void testATemplateDirectoryThisBuildCannotReadIsRefused() throws Exception {
		Path out = work.resolve("gen");
		generate(genmodel("plain", false, null), out, GenerationEngine.MODEL);
		Map<String, byte[]> before = tree(out);
		try {
			generate(genmodel("dynamic", true, "/unmapped-project/templates"), out, GenerationEngine.MODEL);
			fail("a template directory with no mapping must be refused, not skipped in favour of EMF's templates");
		} catch (GenerationException expected) {
			String message = expected.getMessage();
			assertTrue(message, message.contains("platform:/resource/unmapped-project/"));
			assertTrue(message, message.contains("uriMappings"));
		}
		assertSameTree("the refused run left the output as it was", before, tree(out));
	}

	public void testEcjCompilesThemWhenAsked() throws Exception {
		Path templates = templateDirectory(CLASS_INSERT, "\tint broken = <%=noSuchVariable%>;\n");
		Path out = work.resolve("gen");
		String previous = System.getProperty("emf.codegen.templateCompiler");
		System.setProperty("emf.codegen.templateCompiler", "ecj");
		try {
			// A compile error names the compiler, which is how this test knows ECJ did the compiling.
			try {
				generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
						GenerationEngine.MODEL);
				fail("the broken insert must not compile under ECJ either");
			} catch (GenerationException expected) {
				assertTrue(expected.getMessage(),
						expected.getMessage().contains("org.eclipse.jdt.internal.compiler.tool.EclipseCompiler"));
			}
			templateDirectory(CLASS_INSERT, "\t// " + MARKER + ": <%=genClass.getName()%>\n");
			generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
					GenerationEngine.MODEL);
		} finally {
			if (previous == null) {
				System.clearProperty("emf.codegen.templateCompiler");
			} else {
				System.setProperty("emf.codegen.templateCompiler", previous);
			}
		}
		assertTrue(read(find(out, "LibraryImpl.java")).contains("// " + MARKER + ": Library"));
	}

	public void testAnIconInTheTemplateDirectoryIsTheOneColoured() throws Exception {
		Path precompiled = work.resolve("precompiled");
		generate(genmodel("plain", false, null), precompiled, GenerationEngine.EDIT);
		byte[] emfs = Files.readAllBytes(find(precompiled, "Library.gif"));

		// EMF's own input with one byte of its image data changed. EMF colours an item icon by rewriting the
		// input's palette, so the image data passes through to the output as it is.
		byte[] input;
		try (InputStream in = open("templates/edit/Item.gif")) {
			input = in.readAllBytes();
		}
		input[input.length - 3] ^= 0x01;
		Path templates = work.resolve("templates-project/templates");
		Files.createDirectories(templates.resolve("edit"));
		Files.write(templates.resolve("edit/Item.gif"), input);

		Path out = work.resolve("gen");
		generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
				GenerationEngine.EDIT);
		byte[] ours = Files.readAllBytes(find(out, "Library.gif"));
		assertEquals("the same icon size", emfs.length, ours.length);
		assertFalse("coloured from the template directory's input, not EMF's", Arrays.equals(emfs, ours));
		assertEquals("which differs exactly where the input does", emfs[emfs.length - 3] ^ 0x01, ours[ours.length - 3]);
	}

	public void testMergeRulesInTheTemplateDirectoryAreTheOnesUsed() throws Exception {
		// EMF's own rules without their pull rules: JMerge then copies nothing from the new source into the
		// existing file, so a hand edit to a @generated method survives regeneration, where EMF's rules undo it.
		String rules;
		try (InputStream in = open("templates/emf-merge.xml")) {
			rules = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		String withoutPulls = rules.replaceAll("(?s)<merge:pull\\b.*?/>", "");
		assertFalse("the fixture removed EMF's pull rules", withoutPulls.equals(rules));
		Path templates = templateDirectory("emf-merge.xml", withoutPulls);

		for (boolean ours : new boolean[] {false, true}) {
			Path out = work.resolve(ours ? "with-rules" : "without-rules");
			generate(genmodel("plain", false, null), out, GenerationEngine.MODEL);
			Path library = find(out, "LibraryImpl.java");
			String generated = read(library);
			String edited = generated.replaceFirst("(eStaticClass\\(\\) \\{\\s*return )", "$1/* edited */ ");
			assertFalse("the fixture edited eStaticClass", edited.equals(generated));
			Files.write(library, edited.getBytes(StandardCharsets.UTF_8));
			if (!ours) {
				Files.delete(templates.resolve("emf-merge.xml"));
			} else {
				Files.write(templates.resolve("emf-merge.xml"), withoutPulls.getBytes(StandardCharsets.UTF_8));
			}
			generate(genmodel("dynamic", true, "/templates-project/templates"), out, mapping(templates),
					GenerationEngine.MODEL);
			assertEquals(ours ? "the template directory's rules kept the edit" : "EMF's rules undid the edit", ours,
					read(library).contains("/* edited */"));
		}
	}

	public void testIgnoringTheAttributeGeneratesFromThePrecompiledTemplatesWithAWarning() throws Exception {
		Path templates = templateDirectory(CLASS_INSERT, "\t// " + MARKER + "\n");
		Path out = work.resolve("gen");
		List<String> warnings = new ArrayList<String>();
		Map<String, String> outputs = new TreeMap<String, String>();
		outputs.put(GenerationEngine.MODEL, out.toString());
		GenerationEngine.run(genmodel("dynamic", true, "/templates-project/templates").toString(), outputs, true,
				mapping(templates), null, null, true, warnings::add);
		String library = read(find(out, "LibraryImpl.java"));
		assertTrue("the precompiled templates generated a real LibraryImpl.java", library.length() > 1000);
		assertFalse("and not the template directory's", library.contains(MARKER));
		assertEquals(warnings.toString(), 1, warnings.size());
		assertTrue(warnings.get(0), warnings.get(0).contains("dynamicTemplates"));
		assertTrue(warnings.get(0), warnings.get(0).contains("/templates-project/templates"));
		assertTrue("the genmodel file itself is not changed",
				read(work.resolve("model-dynamic/library.genmodel")).contains("dynamicTemplates=\"true\""));
	}

	public void testARunThatWritesAnEmptyFileFails() throws Exception {
		if (!InProcessBuild.compilerAvailable()) {
			System.out.println("SKIP " + getName() + ": no system Java compiler (JRE runtime)");
			return;
		}
		Path sources = work.resolve("factory-src/com/example/codegen/broken");
		Files.createDirectories(sources);
		Files.write(sources.resolve("BrokenManifestGeneratorAdapterFactory.java"),
				BROKEN_FACTORY_SOURCE.getBytes(StandardCharsets.UTF_8));
		Path classes = work.resolve("factory-classes");
		InProcessBuild.Result build = InProcessBuild.compile(work.resolve("factory-src"), classes);
		assertTrue("the test's factory must compile; diagnostics:\n" + build.diagnostics, build.success);

		Map<String, String> outputs = new TreeMap<String, String>();
		Path out = work.resolve("gen");
		outputs.put(GenerationEngine.MODEL, out.toString());
		try {
			GenerationEngine.run(genmodel("plain", false, null).toString(), outputs, true, null,
					Collections.singletonList(BROKEN_FACTORY), Collections.singletonList(classes.toString()), false,
					null);
			fail("a run whose manifest template had no class wrote an empty MANIFEST.MF and must fail");
		} catch (GenerationException expected) {
			String message = expected.getMessage();
			assertTrue(message, message.contains("empty"));
			assertTrue(message, message.replace('\\', '/').contains("META-INF/MANIFEST.MF"));
		}
	}

	// -------------------------------------------------------------------------------------------------------------

	private void generate(Path genmodel, Path out, String... types) throws Exception {
		generate(genmodel, out, null, types);
	}

	private void generate(Path genmodel, Path out, Map<String, String> uriMappings, String... types) throws Exception {
		Map<String, String> outputs = new TreeMap<String, String>();
		for (String type : types) {
			outputs.put(type, out.resolve(type.toLowerCase()).toString());
		}
		GenerationEngine.run(genmodel.toString(), outputs, true, uriMappings, null, null, false, null);
	}

	/** A template directory under {@code work/templates-project/templates} holding one file. */
	private Path templateDirectory(String relativePath, String content) throws Exception {
		Path templates = work.resolve("templates-project/templates");
		Path file = templates.resolve(relativePath);
		Files.createDirectories(file.getParent());
		Files.write(file, content.getBytes(StandardCharsets.UTF_8));
		return templates;
	}

	/** Maps the template directory's project, as a build maps a workspace project. */
	private Map<String, String> mapping(Path templates) {
		Map<String, String> mappings = new TreeMap<String, String>();
		mappings.put("platform:/resource/templates-project/", templates.getParent().toUri().toString());
		return mappings;
	}

	/**
	 * The Library 1.0.0 genmodel and its ecore, with {@code dynamicTemplates} set or not, and a template
	 * directory or none. Each variant is {@code library.genmodel} in its own directory, since the generated
	 * {@code plugin.xml} records the genmodel's file name.
	 */
	private Path genmodel(String name, boolean dynamicTemplates, String templateDirectory) throws Exception {
		Path modelDir = work.resolve("model-" + name);
		Files.createDirectories(modelDir);
		Path ecore = modelDir.resolve("library.ecore");
		if (!Files.exists(ecore)) {
			try (InputStream in = open("fixtures/library/library.ecore")) {
				Files.copy(in, ecore);
			}
		}
		String genmodel;
		try (InputStream in = open("fixtures/library/library.genmodel")) {
			genmodel = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		String attributes = (dynamicTemplates ? "dynamicTemplates=\"true\" " : "")
				+ (templateDirectory == null ? "" : "templateDirectory=\"" + templateDirectory + "\" ");
		if (!attributes.isEmpty()) {
			String marked = genmodel.replaceFirst("<genmodel:GenModel ", "<genmodel:GenModel " + attributes);
			assertFalse("the fixture took the attributes", marked.equals(genmodel));
			genmodel = marked;
		}
		Path file = modelDir.resolve("library.genmodel");
		Files.write(file, genmodel.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private InputStream open(String resource) {
		InputStream in = getClass().getClassLoader().getResourceAsStream(resource);
		assertNotNull("fixture resource on the classpath: " + resource, in);
		return in;
	}

	/** Every file under {@code root}, by path relative to it, with its bytes. */
	private static Map<String, byte[]> tree(Path root) throws Exception {
		Map<String, byte[]> files = new TreeMap<String, byte[]>();
		try (Stream<Path> paths = Files.walk(root)) {
			for (Path path : (Iterable<Path>) paths.filter(Files::isRegularFile)::iterator) {
				files.put(root.relativize(path).toString().replace('\\', '/'), Files.readAllBytes(path));
			}
		}
		return files;
	}

	private static void assertSameTree(String what, Map<String, byte[]> expected, Map<String, byte[]> actual) {
		assertEquals(what + ": the same files", expected.keySet(), actual.keySet());
		List<String> differ = new ArrayList<String>();
		for (Map.Entry<String, byte[]> e : expected.entrySet()) {
			if (!Arrays.equals(e.getValue(), actual.get(e.getKey()))) {
				differ.add(e.getKey());
			}
		}
		assertTrue(what + ": byte-identical, but these differ: " + differ, differ.isEmpty());
	}

	private static String read(Path file) throws Exception {
		return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
	}

	private static Path find(Path root, String fileName) throws Exception {
		try (Stream<Path> paths = Files.walk(root)) {
			for (Path path : (Iterable<Path>) paths::iterator) {
				if (path.getFileName().toString().equals(fileName)) {
					return path;
				}
			}
		}
		fail("no " + fileName + " under " + root);
		return null;
	}
}
