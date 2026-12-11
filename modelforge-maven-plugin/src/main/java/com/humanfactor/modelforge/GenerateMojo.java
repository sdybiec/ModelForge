package com.humanfactor.modelforge;

import java.io.File;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.sonatype.plexus.build.incremental.BuildContext;

/**
 * Generates EMF model code from a {@code .genmodel} without an Eclipse runtime,
 * using JMerge so {@code @generated NOT} hand edits survive regeneration.
 *
 * <p>
 * Bound to {@code generate-sources} by default and registers each output
 * directory as a compile source root. Each requested project type
 * ({@code MODEL} / {@code EDIT} / {@code EDITOR} / {@code TESTS}) is routed to its
 * own directory, so a split-module layout is possible. The generator mutates
 * process-global EMF statics; by default each execution runs in a fresh, isolated
 * class loader so repeated invocations in one reactor (or the Maven daemon) do not
 * cross-talk.
 * </p>
 */
@Mojo(name = "generate", defaultPhase = LifecyclePhase.GENERATE_SOURCES, threadSafe = false, requiresProject = true)
public class GenerateMojo extends AbstractMojo {

	/** The {@code .genmodel} to generate from. */
	@Parameter(property = "emf.genmodel", required = true)
	private File genmodel;

	/** Where generated {@code MODEL} sources are written. */
	@Parameter(property = "emf.outputDirectory", defaultValue = "${project.build.directory}/generated-sources/emf")
	private File outputDirectory;

	/** Where generated {@code EDIT} sources are written (when {@code EDIT} is requested). */
	@Parameter(property = "emf.editOutputDirectory", defaultValue = "${project.build.directory}/generated-sources/emf-edit")
	private File editOutputDirectory;

	/** Where generated {@code EDITOR} sources are written (when {@code EDITOR} is requested). */
	@Parameter(property = "emf.editorOutputDirectory", defaultValue = "${project.build.directory}/generated-sources/emf-editor")
	private File editorOutputDirectory;

	/** Where generated {@code TESTS} sources are written (when {@code TESTS} is requested). */
	@Parameter(property = "emf.testsOutputDirectory", defaultValue = "${project.build.directory}/generated-sources/emf-tests")
	private File testsOutputDirectory;

	/**
	 * Project types to generate: any of {@code MODEL}, {@code EDIT}, {@code EDITOR}
	 * and {@code TESTS}, each written to its own output directory. Unset, {@code MODEL},
	 * unless {@code customProjectTypes} are given: then only those.
	 */
	@Parameter(property = "emf.projectTypes")
	private String[] projectTypes;

	/**
	 * Project types that the {@code generatorAdapterFactories} add, generated after
	 * {@code projectTypes}. Each {@code <customProjectType>} gives its full {@code <name>},
	 * the {@code <workspaceDirectory>} its adapters write to, as they would in Eclipse
	 * (such as {@code /org.example.library.app}), and the {@code <outputDirectory>} that
	 * everything they write under it goes to. An output directory is not added as a
	 * compile source root, since it holds a whole project; add the folder its sources go
	 * to yourself where the build should compile them.
	 */
	@Parameter
	private List<CustomProjectType> customProjectTypes;

	/**
	 * Make a read-only generated file writable and write it, as EMF's
	 * {@code forceOverwrite} does. When false, EMF leaves such a file as it was and writes
	 * the new content beside it as {@code .<name>.new}, and the plugin warns, naming each.
	 * Overrides the genmodel's own {@code forceOverwrite}. (Files JMerge merges are
	 * written whatever this says; it is about read-only files only.)
	 */
	@Parameter(property = "emf.forceOverwrite", defaultValue = "true")
	private boolean forceOverwrite;

	/**
	 * Extra {@code sourceURI -> targetURI} mappings applied to EMF's global URI map,
	 * e.g. to resolve {@code platform:/plugin/...} references in the genmodel. Each is
	 * a {@code <property>} with the source URI as its {@code <name>} and the target as
	 * its {@code <value>}; a source ending in {@code /} maps every URI under it.
	 *
	 * <p>
	 * {@link java.util.Properties} rather than a {@code Map}, because Maven takes a
	 * {@code Map}'s keys from element names, and a URI, with its {@code :} and
	 * {@code /}, cannot be one: the only way to write such a mapping was a POM Maven
	 * refuses to parse.
	 * </p>
	 */
	@Parameter
	private Properties uriMappings;

	/**
	 * Generator adapter factories to generate through, in place of EMF's own
	 * {@code GenModelGeneratorAdapterFactory}: fully qualified class names, each a
	 * {@code GeneratorAdapterFactory} with a public static {@code DESCRIPTOR} or a
	 * public no-argument constructor. This is how precompiled custom templates reach
	 * a build: a factory's adapters name the template classes. (A genmodel's dynamic
	 * templates need no factory; the plugin compiles them.) Empty keeps
	 * EMF's factory; to add to EMF's generation rather than replace it, extend EMF's
	 * factory or list it too. The classes come from the plugin's dependencies or
	 * from {@link #generatorClasspath}.
	 */
	@Parameter
	private List<String> generatorAdapterFactories;

	/**
	 * Jars or class directories the {@link #generatorAdapterFactories} are loaded
	 * from, besides the plugin's dependencies — for example
	 * <code>${project.build.outputDirectory}</code>, to use factories the same project
	 * compiles (bind the execution to {@code process-classes} so they exist).
	 */
	@Parameter
	private List<File> generatorClasspath;

	/** Register each requested project type's output directory as a compile source root. */
	@Parameter(property = "emf.addCompileSourceRoot", defaultValue = "true")
	private boolean addCompileSourceRoot;

	/**
	 * Skip generation when every requested output directory holds {@code .java}
	 * files newer than the genmodel and its sibling {@code .ecore}. A missing or
	 * empty output directory counts as out of date.
	 */
	@Parameter(property = "emf.checkStaleness", defaultValue = "true")
	private boolean checkStaleness;

	/**
	 * Verbose logging: when {@code true}, log every generated file. When {@code false}
	 * (default, compact) only the file count is logged. The file list is always
	 * available at debug level ({@code -X}).
	 */
	@Parameter(property = "emf.verbose", defaultValue = "false")
	private boolean verbose;

	/**
	 * Run the generator in a dedicated class loader so its global EMF statics do not
	 * leak between executions. Disable only to debug against the plugin class loader.
	 */
	@Parameter(property = "emf.isolatedClassLoader", defaultValue = "true")
	private boolean isolatedClassLoader;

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

	public void execute() throws MojoExecutionException, MojoFailureException {
		if (skip) {
			getLog().info("Skipping EMF code generation (emf.skip=true).");
			return;
		}
		if (genmodel == null || !genmodel.isFile()) {
			throw new MojoFailureException("genmodel not found: " + genmodel);
		}

		Map<String, String> outputs = outputDirsByType();

		if (addCompileSourceRoot) {
			for (String type : requestedTypes()) {
				project.addCompileSourceRoot(outputs.get(type));
			}
		}

		if (checkStaleness && isUpToDate(outputs.values())) {
			getLog().info("EMF model code is up to date (genmodel older than generated sources); skipping.");
			return;
		}

		getLog().info("Generating EMF model code from " + genmodel.getName() + " for " + outputs.keySet()
				+ " into " + outputs.values()
				+ (generatorAdapterFactories == null || generatorAdapterFactories.isEmpty() ? ""
						: " through " + generatorAdapterFactories));
		try {
			List<String> generated = isolatedClassLoader ? runIsolated(outputs) : runInProcess(outputs);
			logGenerated(generated, outputs.values());
		} catch (GenerationException e) {
			throw new MojoFailureException(e.getMessage(), e);
		}

		if (buildContext != null) {
			for (String dir : outputs.values()) {
				buildContext.refresh(new File(dir));
			}
		}
	}

	/**
	 * Compact mode (default): log how many files were generated. Verbose mode
	 * ({@code emf.verbose=true}): also list each generated file (relative to its
	 * output directory). At debug level the list is always emitted.
	 */
	private void logGenerated(List<String> generated, Collection<String> outputDirs) {
		getLog().info("Generated " + generated.size() + " file(s).");
		if (verbose) {
			for (String path : generated) {
				getLog().info("  " + relativize(path, outputDirs));
			}
		} else if (getLog().isDebugEnabled()) {
			for (String path : generated) {
				getLog().debug("  " + relativize(path, outputDirs));
			}
		}
	}

	/** Strips the longest matching output-directory prefix for readable logging. */
	private static String relativize(String path, Collection<String> outputDirs) {
		String best = null;
		for (String dir : outputDirs) {
			String prefix = dir.endsWith(File.separator) ? dir : dir + File.separator;
			if (path.startsWith(prefix) && (best == null || prefix.length() > best.length())) {
				best = prefix;
			}
		}
		return best == null ? path : path.substring(best.length());
	}

	/** The requested project types mapped to their (absolute) output directories. */
	private Map<String, String> outputDirsByType() throws MojoFailureException {
		Map<String, String> outputs = new LinkedHashMap<String, String>();
		for (String type : requestedTypes()) {
			outputs.put(type, outputDirectoryFor(type).getAbsolutePath());
		}
		if (customProjectTypes != null) {
			for (CustomProjectType custom : customProjectTypes) {
				String name = custom.getName() == null ? "" : custom.getName().trim();
				if (name.indexOf('.') <= 0) {
					throw new MojoFailureException("A customProjectType needs the project type's full <name>, such as"
							+ " org.example.codegen.ApplicationProject" + (name.isEmpty() ? "" : "; got '" + name + "'"));
				}
				if (custom.getOutputDirectory() == null) {
					throw new MojoFailureException("customProjectType " + name + " needs an <outputDirectory>");
				}
				workspaceDirectory(custom);
				if (outputs.put(name, custom.getOutputDirectory().getAbsolutePath()) != null) {
					throw new MojoFailureException("customProjectType " + name + " is given twice");
				}
			}
		}
		return outputs;
	}

	private List<String> requestedTypes() {
		List<String> types = new ArrayList<String>();
		if (projectTypes == null || projectTypes.length == 0) {
			if (customProjectTypes == null || customProjectTypes.isEmpty()) {
				types.add("MODEL");
			}
		} else {
			for (String t : projectTypes) {
				types.add(t.trim().toUpperCase());
			}
		}
		return types;
	}

	private File outputDirectoryFor(String type) throws MojoFailureException {
		if ("MODEL".equals(type)) {
			return outputDirectory;
		} else if ("EDIT".equals(type)) {
			return editOutputDirectory;
		} else if ("EDITOR".equals(type)) {
			return editorOutputDirectory;
		} else if ("TESTS".equals(type)) {
			return testsOutputDirectory;
		}
		throw new MojoFailureException("Unknown projectType '" + type + "' (expected MODEL, EDIT, EDITOR or TESTS)");
	}

	private List<String> runInProcess(Map<String, String> outputs) throws GenerationException {
		return GenerationEngine.run(genmodel.getAbsolutePath(), outputs, forceOverwrite, uriMappings(),
				generatorAdapterFactories, generatorClasspath(), ignoreDynamicTemplates, warning -> getLog().warn(warning));
	}

	/**
	 * Runs {@link GenerationEngine#run} in a class loader that reloads EMF and the
	 * engine fresh from the plugin's own jars, with only the JDK as parent — so the
	 * generator's global statics ({@code URIConverter.URI_MAP}, package registries)
	 * are discarded with the loader after each execution. Config crosses the loader
	 * boundary as JDK types only, so there is no cast conflict.
	 */
	private List<String> runIsolated(Map<String, String> outputs) throws GenerationException {
		ClassLoader pluginLoader = getClass().getClassLoader();
		if (!(pluginLoader instanceof URLClassLoader)) {
			getLog().warn("Plugin class loader is not a URLClassLoader; falling back to in-process generation.");
			return runInProcess(outputs);
		}
		return IsolatedGeneration.run(pluginLoader, genmodel.getAbsolutePath(), outputs, forceOverwrite, uriMappings(),
				generatorAdapterFactories, generatorClasspath(), ignoreDynamicTemplates, warning -> getLog().warn(warning));
	}

	private List<String> generatorClasspath() {
		List<String> paths = new ArrayList<String>();
		if (generatorClasspath != null) {
			for (File element : generatorClasspath) {
				paths.add(element.getAbsolutePath());
			}
		}
		return paths;
	}

	private Map<String, String> uriMappings() {
		Map<String, String> mappings = new LinkedHashMap<String, String>();
		if (uriMappings != null) {
			for (String source : uriMappings.stringPropertyNames()) {
				mappings.put(source, uriMappings.getProperty(source));
			}
		}
		if (customProjectTypes != null) {
			for (CustomProjectType custom : customProjectTypes) {
				// File.toURI ends in / only for a directory that exists already; a prefix mapping needs it.
				String target = custom.getOutputDirectory().getAbsoluteFile().toURI().toString();
				mappings.put("platform:/resource" + trimmedWorkspaceDirectory(custom) + "/",
						target.endsWith("/") ? target : target + "/");
			}
		}
		return mappings;
	}

	/** A custom project type's workspace directory, without a trailing {@code /}. */
	private static String trimmedWorkspaceDirectory(CustomProjectType custom) {
		String directory = custom.getWorkspaceDirectory() == null ? "" : custom.getWorkspaceDirectory().trim();
		while (directory.endsWith("/")) {
			directory = directory.substring(0, directory.length() - 1);
		}
		return directory;
	}

	/** Checks that a custom project type's workspace directory starts with {@code /}. */
	private static void workspaceDirectory(CustomProjectType custom) throws MojoFailureException {
		String directory = trimmedWorkspaceDirectory(custom);
		if (!directory.startsWith("/") || directory.length() < 2) {
			throw new MojoFailureException("customProjectType " + custom.getName() + " needs the <workspaceDirectory>"
					+ " its adapters write to, starting with /, such as /org.example.library.app");
		}
	}

	/**
	 * @return {@code true} if every requested output directory holds {@code .java}
	 *         files and the oldest of them (across all directories) is newer than the
	 *         genmodel (and its sibling ecore). A missing or empty requested directory
	 *         means "stale" so a newly-added project type is generated.
	 */
	private boolean isUpToDate(Collection<String> outputDirs) {
		long oldestOutput = Long.MAX_VALUE;
		for (String d : outputDirs) {
			File dir = new File(d);
			if (!dir.isDirectory()) {
				return false;
			}
			long[] oldest = { Long.MAX_VALUE };
			boolean[] any = { false };
			walk(dir, oldest, any);
			if (!any[0]) {
				return false;
			}
			oldestOutput = Math.min(oldestOutput, oldest[0]);
		}
		if (oldestOutput == Long.MAX_VALUE) {
			return false;
		}
		long newestInput = genmodel.lastModified();
		File ecore = new File(genmodel.getParentFile(), stripExtension(genmodel.getName()) + ".ecore");
		if (ecore.isFile()) {
			newestInput = Math.max(newestInput, ecore.lastModified());
		}
		return oldestOutput > newestInput;
	}

	private void walk(File dir, long[] oldest, boolean[] any) {
		File[] children = dir.listFiles();
		if (children == null) {
			return;
		}
		for (File child : children) {
			if (child.isDirectory()) {
				walk(child, oldest, any);
			} else if (child.getName().endsWith(".java")) {
				any[0] = true;
				oldest[0] = Math.min(oldest[0], child.lastModified());
			}
		}
	}

	private static String stripExtension(String name) {
		int dot = name.lastIndexOf('.');
		return dot < 0 ? name : name.substring(0, dot);
	}
}
