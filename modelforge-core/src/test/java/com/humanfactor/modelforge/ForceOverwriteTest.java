package com.humanfactor.modelforge;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;


/**
 * The engine's {@code forceOverwrite} decides what happens to a generated file that is read-only, whatever the genmodel
 * says.
 *
 * <p><b>What the option is.</b> EMF's {@code Generator.Options.forceOverwrite} means "overwrite read-only files". With
 * it on, the generator makes a read-only target writable and writes it. With it off, it leaves the target as it was
 * and writes the new content beside it as {@code .Name.java.new}.
 *
 * <p><b>The defect this guards.</b> The engine used to set the option on the generator after {@code setInput}, and
 * EMF's {@code GenModelGeneratorAdapterFactory} copies the genmodel's own {@code forceOverwrite} over it when
 * generation starts. So the parameter did nothing, and the genmodel's value (by default {@code false}) always won. A
 * read-only generated file then stayed stale, its new content went into a hidden {@code .new} file, and the build
 * reported success.
 *
 * <p>A read-only file is one {@link File#canWrite()} says no to, which for root is never. The tests say so and
 * return when the user running them can write a read-only file.
 */
public class ForceOverwriteTest extends GenerationTestBase {

	private static final String STALE = "/* stale */ ";

	public void testForceOverwriteRegeneratesAReadOnlyFile() throws Exception {
		Path library = staleReadOnlyLibrary(false);
		if (library == null) {
			return;
		}
		List<String> warnings = generate(genmodel(false), true);
		assertFalse("the read-only file was regenerated", read(library).contains(STALE));
		assertTrue("and is writable again, as EMF leaves it", library.toFile().canWrite());
		assertFalse("with nothing written beside it", Files.exists(beside(library)));
		assertEquals(warnings.toString(), 0, warnings.size());
	}

	public void testWithoutItAReadOnlyFileIsLeftAndTheNewContentGoesBesideItWithAWarning() throws Exception {
		Path library = staleReadOnlyLibrary(false);
		if (library == null) {
			return;
		}
		List<String> warnings = generate(genmodel(false), false);
		assertTrue("the read-only file is left as it was", read(library).contains(STALE));
		assertTrue("its new content is beside it", Files.exists(beside(library)));
		assertFalse(read(beside(library)).contains(STALE));
		assertEquals(warnings.toString(), 1, warnings.size());
		assertTrue(warnings.get(0), warnings.get(0).contains("LibraryImpl.java"));
		assertTrue(warnings.get(0), warnings.get(0).contains("forceOverwrite"));
	}

	public void testTheParameterWinsOverTheGenmodel() throws Exception {
		Path library = staleReadOnlyLibrary(true);
		if (library == null) {
			return;
		}
		generate(genmodel(true), false);
		assertTrue("the genmodel's forceOverwrite=\"true\" did not override the parameter",
				read(library).contains(STALE));
		assertTrue(Files.exists(beside(library)));
	}

	/** Makes everything writable again, since Windows will not delete a read-only file. */
	@Override
	protected void tearDown() throws Exception {
		if (work != null && Files.exists(work)) {
			try (Stream<Path> paths = Files.walk(work)) {
				paths.forEach(path -> path.toFile().setWritable(true, false));
			}
		}
		super.tearDown();
	}

	// -------------------------------------------------------------------------------------------------------------

	/**
	 * Generates the model once, edits a {@code @generated} method in {@code LibraryImpl.java} and makes the file
	 * read-only; null, after saying why, when this user can write a read-only file anyway.
	 */
	private Path staleReadOnlyLibrary(boolean genmodelForceOverwrite) throws Exception {
		generate(genmodel(genmodelForceOverwrite), true);
		Path library = find(work.resolve("gen"), "LibraryImpl.java");
		String generated = read(library);
		String stale = generated.replaceFirst("(eStaticClass\\(\\) \\{\\s*return )", "$1" + STALE);
		assertFalse("the fixture edited eStaticClass", stale.equals(generated));
		Files.write(library, stale.getBytes(StandardCharsets.UTF_8));
		assertTrue(library.toFile().setWritable(false, false));
		if (library.toFile().canWrite()) {
			System.out.println("SKIP " + getName() + ": this user can write a read-only file (root), so EMF never"
					+ " sees one");
			return null;
		}
		return library;
	}

	private List<String> generate(Path genmodel, boolean forceOverwrite) throws Exception {
		Map<String, String> outputs = new TreeMap<String, String>();
		outputs.put(GenerationEngine.MODEL, work.resolve("gen").toString());
		List<String> warnings = new ArrayList<String>();
		GenerationEngine.run(genmodel.toString(), outputs, forceOverwrite, null, null, null, false, warnings::add);
		return warnings;
	}

	private static Path beside(Path file) {
		return file.resolveSibling("." + file.getFileName() + ".new");
	}

	/** The Library 1.0.0 genmodel, with {@code forceOverwrite} set on it or not. */
	private Path genmodel(boolean forceOverwrite) throws Exception {
		Path modelDir = work.resolve("model");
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
		if (forceOverwrite) {
			String marked = genmodel.replaceFirst("<genmodel:GenModel ", "<genmodel:GenModel forceOverwrite=\"true\" ");
			assertFalse("the fixture took the attribute", marked.equals(genmodel));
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
