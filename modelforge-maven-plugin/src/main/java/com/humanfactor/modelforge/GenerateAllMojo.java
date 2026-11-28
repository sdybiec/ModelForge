package com.humanfactor.modelforge;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.sonatype.plexus.build.incremental.BuildContext;

/**
 * Generates EMF model code for <b>every</b> {@code .genmodel} under a directory — the one command
 * for a project that keeps several genmodels, such as a versioned model with one genmodel per
 * version (each in its own version-suffixed package: {@code library230}, {@code widget200}, …).
 * Regenerating those genmodel-by-genmodel is the tedious step this removes.
 *
 * <p>It finds all genmodels beneath {@code modelDirectory} and generates each in its own fresh,
 * isolated class loader (so their process-global EMF statics never cross-talk). Because each
 * genmodel declares its own version-suffixed package, they all generate into distinct sub-packages
 * of one {@code outputDirectory}.
 *
 * <pre>{@code
 * mvn com.humanfactor.modelforge:modelforge-maven-plugin:generate-all \
 *     -Demf.modelDirectory=src/main/resources/model -Demf.outputDirectory=src/main/java
 * }</pre>
 * Not bound to a phase by default (run it when versions change); bind it to {@code generate-sources}
 * in your build if you want it every compile.
 */
@Mojo(name = "generate-all", threadSafe = false, requiresProject = true)
public class GenerateAllMojo extends AbstractMojo {

	/** Root directory scanned (recursively) for {@code .genmodel} files. */
	@Parameter(property = "emf.modelDirectory", defaultValue = "src/main/resources/model")
	private File modelDirectory;

	/** Where generated {@code MODEL} sources are written (each genmodel routes to its own package). */
	@Parameter(property = "emf.outputDirectory", defaultValue = "${project.build.sourceDirectory}")
	private File outputDirectory;

	/**
	 * Make a read-only generated file writable and write it, as EMF's
	 * {@code forceOverwrite} does. When false, EMF leaves such a file as it was and writes
	 * the new content beside it as {@code .<name>.new}, and the plugin warns, naming each.
	 * Overrides the genmodel's own {@code forceOverwrite}. (Files JMerge merges are
	 * written whatever this says; it is about read-only files only.)
	 */
	@Parameter(property = "emf.forceOverwrite", defaultValue = "true")
	private boolean forceOverwrite;

	/** Register {@link #outputDirectory} as a compile source root. */
	@Parameter(property = "emf.addCompileSourceRoot", defaultValue = "true")
	private boolean addCompileSourceRoot;

	/**
	 * Generator adapter factories to generate every genmodel through, in place of
	 * EMF's own; as for {@code generate}'s parameter of the same name.
	 */
	@Parameter
	private List<String> generatorAdapterFactories;

	/** Jars or class directories the {@link #generatorAdapterFactories} load from; as for {@code generate}. */
	@Parameter
	private List<File> generatorClasspath;

	/**
	 * Generate from the precompiled templates even when the genmodel sets
	 * {@code dynamicTemplates}, with a warning. By default the plugin compiles such a
	 * genmodel's templates itself, as Eclipse would: its {@code templateDirectory}
	 * first, EMF's own templates after, before anything is written. (EMF alone compiles
	 * none outside Eclipse, so every template would generate an empty string.) Set this
	 * where the genmodel keeps {@code dynamicTemplates} for the Eclipse IDE and the
	 * Maven build should use precompiled templates instead (EMF's own, or those of the
	 * named {@code generatorAdapterFactories}).
	 */
	@Parameter(property = "emf.ignoreDynamicTemplates", defaultValue = "false")
	private boolean ignoreDynamicTemplates;

	/** Skip execution entirely. */
	@Parameter(property = "emf.skip", defaultValue = "false")
	private boolean skip;

	@Parameter(defaultValue = "${project}", readonly = true, required = true)
	private MavenProject project;

	@Component
	private BuildContext buildContext;

	public void execute() throws MojoFailureException {
		if (skip) {
			getLog().info("Skipping EMF code generation (emf.skip=true).");
			return;
		}
		if (modelDirectory == null || !modelDirectory.isDirectory()) {
			getLog().info("No model directory " + modelDirectory + "; nothing to generate.");
			return;
		}
		List<Path> genmodels = findGenmodels(modelDirectory.toPath());
		if (genmodels.isEmpty()) {
			getLog().info("No .genmodel files under " + modelDirectory + "; nothing to generate.");
			return;
		}

		String modelOut = outputDirectory.getAbsolutePath();
		Map<String, String> outputs = new LinkedHashMap<String, String>();
		outputs.put("MODEL", modelOut);
		if (addCompileSourceRoot) {
			project.addCompileSourceRoot(modelOut);
		}

		getLog().info("Generating EMF model code for " + genmodels.size() + " genmodel(s) into " + modelOut);
		int totalFiles = 0;
		List<String> failures = new ArrayList<String>();
		for (Path genmodel : genmodels) {
			try {
				List<String> written = IsolatedGeneration.run(getClass().getClassLoader(),
						genmodel.toAbsolutePath().toString(), outputs, forceOverwrite, null, generatorAdapterFactories,
						factoryClasspath(), ignoreDynamicTemplates, warning -> getLog().warn(warning));
				totalFiles += written.size();
				getLog().info("  " + modelDirectory.toPath().relativize(genmodel) + " -> " + written.size()
						+ " file(s)");
			} catch (GenerationException e) {
				failures.add(genmodel + ": " + e.getMessage());
				getLog().error("  " + genmodel + " FAILED: " + e.getMessage());
			}
		}

		if (buildContext != null) {
			buildContext.refresh(new File(modelOut));
		}
		getLog().info("Generated " + totalFiles + " file(s) from " + (genmodels.size() - failures.size()) + " of "
				+ genmodels.size() + " genmodel(s).");
		if (!failures.isEmpty()) {
			throw new MojoFailureException(failures.size() + " genmodel(s) failed to generate:\n  "
					+ String.join("\n  ", failures));
		}
	}

	private List<String> factoryClasspath() {
		List<String> paths = new ArrayList<String>();
		if (generatorClasspath != null) {
			for (File element : generatorClasspath) {
				paths.add(element.getAbsolutePath());
			}
		}
		return paths;
	}

	/** Every {@code *.genmodel} beneath {@code root}, sorted for stable ordering. */
	private List<Path> findGenmodels(Path root) throws MojoFailureException {
		List<Path> genmodels = new ArrayList<Path>();
		try (java.util.stream.Stream<Path> walk = Files.walk(root)) {
			for (Path p : (Iterable<Path>) walk::iterator) {
				if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(".genmodel")) {
					genmodels.add(p);
				}
			}
		} catch (IOException e) {
			throw new MojoFailureException("could not scan " + root + " for genmodels: " + e.getMessage(), e);
		}
		Collections.sort(genmodels);
		return genmodels;
	}
}
