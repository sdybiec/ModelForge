package com.humanfactor.modelforge;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.eclipse.emf.codegen.ecore.generator.Generator;
import org.eclipse.emf.codegen.ecore.generator.GeneratorAdapterFactory;
import org.eclipse.emf.codegen.ecore.genmodel.GenModel;
import org.eclipse.emf.codegen.ecore.genmodel.GenModelPackage;
import org.eclipse.emf.codegen.ecore.genmodel.generator.GenBaseGeneratorAdapter;
import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory;
import org.eclipse.emf.common.EMFPlugin;
import org.eclipse.emf.common.util.BasicMonitor;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EcorePackage;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.URIConverter;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.xmi.impl.EcoreResourceFactoryImpl;
import org.eclipse.emf.ecore.xmi.impl.XMIResourceFactoryImpl;

/**
 * Standalone (headless, no Eclipse workbench) EMF code-generation engine. Given a
 * {@code .genmodel}, it regenerates the requested project types (MODEL / EDIT /
 * EDITOR / TESTS), each into its own output directory, using JMerge so
 * {@code @generated NOT} hand edits survive.
 *
 * <p>
 * This is a plain library class with no Maven or Eclipse-runtime dependency, so
 * it is equally usable from the Maven plugin's {@code generate} goal, a JUnit test,
 * or a {@code main}. Two things make it work without an Eclipse runtime:
 * </p>
 * <ul>
 * <li>the {@code usedGenPackages} reference to
 * {@code platform:/plugin/org.eclipse.emf.ecore/model/Ecore.genmodel} is
 * URI-mapped to the copy bundled inside the {@code org.eclipse.emf.ecore}
 * jar;</li>
 * <li>the genmodel's {@code modelDirectory} is routed to the chosen output
 * directory via the global {@code URIConverter.URI_MAP}.</li>
 * </ul>
 *
 * <p>
 * The engine mutates process-global EMF statics ({@code URIConverter.URI_MAP},
 * the package registries). It snapshots and restores the {@code URI_MAP} keys it
 * adds so repeated in-process invocations do not leak; for stronger isolation in
 * large parallel reactors, run it in a dedicated class loader with
 * {@link IsolatedGeneration}, as the Maven plugin does.
 * </p>
 *
 * <p>
 * By default the generator uses EMF's own {@link GenModelGeneratorAdapterFactory},
 * and so EMF's own precompiled templates. A caller can name other generator
 * adapter factories instead (see {@link #run(String, Map, boolean, Map, List, List)}),
 * whose adapters may name other precompiled template classes.
 * </p>
 *
 * <p>
 * <b>A genmodel with {@code dynamicTemplates} has its templates compiled here.</b>
 * Inside Eclipse, EMF compiles such a genmodel's templates as it generates, from its
 * {@code templateDirectory} first and EMF's own templates after. Outside one, EMF
 * compiles nothing and skips the precompiled classes as well, so each template
 * returns an empty string: empty files, or, in place, files JMerge has emptied of
 * every {@code @generated} member, with a successful run (measured on EMF 2.43: a
 * 59,448-byte generated editor came back as 5,825 bytes). So the engine compiles
 * them itself, with {@link DynamicTemplates}, before anything is written, and
 * {@code templateDirectory} means here what it means in the IDE. A caller can ask
 * to ignore the attribute instead, in which case it is turned off on the loaded
 * genmodel (never saved) and the precompiled templates are used.
 * </p>
 *
 * <p>
 * <b>And no file may be written empty.</b> A template whose class could not be
 * loaded produces an empty string the same way, whatever the cause. A run that
 * writes an empty file fails, naming it. This catches a fresh output directory; an
 * in-place merge of an empty result is not empty, which is why compiling the
 * dynamic templates, above, is the fix for its one known cause.
 * </p>
 */
public final class GenerationEngine {

	/** Project types the engine can generate, mapping to EMF's adapter constants. */
	public static final String MODEL = "MODEL";
	public static final String EDIT = "EDIT";
	public static final String EDITOR = "EDITOR";
	public static final String TESTS = "TESTS";

	/** Sentinel the genmodel directories are pointed at, mapped to the output dir. */
	private static final String OUTPUT_SENTINEL = "/modelforge-out";

	private GenerationEngine() {
	}

	/**
	 * Generates the requested project types from a genmodel, each into its own
	 * output directory. Signature uses only JDK types so it can be invoked
	 * reflectively across an isolating class loader.
	 *
	 * @param genmodelPath     path to the {@code .genmodel}.
	 * @param outputDirsByType project type ({@code MODEL} / {@code EDIT} /
	 *                         {@code EDITOR} / {@code TESTS}) → the directory that
	 *                         type's sources are written to. The key set selects
	 *                         which types are generated, in its order; must be
	 *                         non-empty. A key may also be another project type's
	 *                         full name, as a generator adapter factory names it
	 *                         (it contains a {@code .}): that type is generated as
	 *                         its adapters decide, so the caller maps where they
	 *                         write ({@code uriMappings}), and its directory is
	 *                         only where the files written are looked for.
	 * @param forceOverwrite   make a read-only generated file writable and write it, as
	 *                         EMF's {@code forceOverwrite} does; otherwise EMF leaves the
	 *                         file as it was and writes the new content beside it as
	 *                         {@code .<name>.new}. Overrides the genmodel's own
	 *                         {@code forceOverwrite}.
	 * @param uriMappings      extra {@code sourceURI -> targetURI} mappings applied
	 *                         to the global URI map (e.g. to resolve referenced
	 *                         models); may be null.
	 * @return the absolute paths of the files written this run (created or modified),
	 *         sorted. Uses only JDK types so it crosses the isolating class loader.
	 * @throws GenerationException on a missing genmodel, an unknown project type,
	 *                             consistency errors, or a generator ERROR diagnostic.
	 */
	public static List<String> run(String genmodelPath, Map<String, String> outputDirsByType, boolean forceOverwrite,
			Map<String, String> uriMappings) throws GenerationException {
		return run(genmodelPath, outputDirsByType, forceOverwrite, uriMappings, null, null);
	}

	/**
	 * As {@link #run(String, Map, boolean, Map)}, generating through the named
	 * generator adapter factories instead of EMF's default one.
	 *
	 * @param generatorAdapterFactories fully qualified names of
	 *                                  {@link GeneratorAdapterFactory} classes to register
	 *                                  for the GenModel package <em>in place of</em> EMF's
	 *                                  {@link GenModelGeneratorAdapterFactory}; null or
	 *                                  empty keeps EMF's. Each class either declares a
	 *                                  public static {@code DESCRIPTOR} of type
	 *                                  {@link GeneratorAdapterFactory.Descriptor} or has a
	 *                                  public no-argument constructor. To add to EMF's
	 *                                  generation rather than replace it, list EMF's class
	 *                                  too, or extend it.
	 * @param generatorClasspath        jars or class directories the factories are loaded
	 *                                  from, besides the engine's own class loader (which,
	 *                                  in the plugin, holds the plugin's dependencies); may
	 *                                  be null.
	 */
	public static List<String> run(String genmodelPath, Map<String, String> outputDirsByType, boolean forceOverwrite,
			Map<String, String> uriMappings, List<String> generatorAdapterFactories, List<String> generatorClasspath)
			throws GenerationException {
		return run(genmodelPath, outputDirsByType, forceOverwrite, uriMappings, generatorAdapterFactories,
				generatorClasspath, false, null);
	}

	/**
	 * As {@link #run(String, Map, boolean, Map, List, List)}, deciding what to do with a
	 * genmodel whose {@code dynamicTemplates} is set.
	 *
	 * @param ignoreDynamicTemplates outside Eclipse, {@code false} compiles the templates of a
	 *                               genmodel with {@code dynamicTemplates}, as Eclipse would,
	 *                               before anything is written; {@code true} turns the
	 *                               attribute off on the loaded genmodel and generates from
	 *                               the precompiled templates
	 * @param warnings               receives a warning when the attribute is ignored; may
	 *                               be null
	 */
	public static List<String> run(String genmodelPath, Map<String, String> outputDirsByType, boolean forceOverwrite,
			Map<String, String> uriMappings, List<String> generatorAdapterFactories, List<String> generatorClasspath,
			boolean ignoreDynamicTemplates, Consumer<String> warnings) throws GenerationException {

		File genmodelFile = new File(genmodelPath).getAbsoluteFile();
		if (!genmodelFile.isFile()) {
			throw new GenerationException("GenModel not found: " + genmodelFile);
		}
		if (outputDirsByType == null || outputDirsByType.isEmpty()) {
			throw new GenerationException("No project types / output directories specified");
		}

		// Normalize: project type -> absolute output directory (created, validated).
		Map<String, File> outputs = new LinkedHashMap<String, File>();
		for (Map.Entry<String, String> e : outputDirsByType.entrySet()) {
			String type = normalizedType(e.getKey());
			File dir = new File(e.getValue()).getAbsoluteFile();
			dir.mkdirs();
			outputs.put(type, dir);
		}

		// Register the metamodels used to read the genmodel/ecore.
		EcorePackage.eINSTANCE.eClass();
		GenModelPackage.eINSTANCE.eClass();

		ResourceSet resourceSet = new ResourceSetImpl();
		Resource.Factory.Registry factories = resourceSet.getResourceFactoryRegistry();
		factories.getExtensionToFactoryMap().put("ecore", new EcoreResourceFactoryImpl());
		factories.getExtensionToFactoryMap().put("genmodel", new EcoreResourceFactoryImpl());
		factories.getExtensionToFactoryMap().put(Resource.Factory.Registry.DEFAULT_EXTENSION,
				new XMIResourceFactoryImpl());
		resourceSet.getPackageRegistry().put(EcorePackage.eNS_URI, EcorePackage.eINSTANCE);
		resourceSet.getPackageRegistry().put(GenModelPackage.eNS_URI, GenModelPackage.eINSTANCE);

		// Use EMF's GLOBAL URI map so every URIConverter the generator creates
		// internally (not just this resource set's) sees these mappings. Track the
		// keys we add so we can remove them afterwards (in-process leak avoidance).
		Map<URI, URI> uriMap = URIConverter.URI_MAP;
		List<URI> addedKeys = new ArrayList<URI>();
		URLClassLoader factoryLoader = null;
		DynamicTemplates dynamicTemplates = null;
		String templateDirectory = null;
		try {
			addMapping(uriMap, addedKeys, "platform:/plugin/org.eclipse.emf.ecore/model/Ecore.genmodel",
					jarModelURI("/model/Ecore.genmodel"));
			addMapping(uriMap, addedKeys, "platform:/plugin/org.eclipse.emf.ecore/model/Ecore.ecore",
					jarModelURI("/model/Ecore.ecore"));
			if (uriMappings != null) {
				for (Map.Entry<String, String> e : uriMappings.entrySet()) {
					addMapping(uriMap, addedKeys, e.getKey(), URI.createURI(e.getValue()));
				}
			}

			// Route each project type's output to its own directory: point the genmodel's
			// per-type directory at a per-type sentinel, mapped to the real output dir.
			for (Map.Entry<String, File> e : outputs.entrySet()) {
				if (!isStandard(e.getKey())) {
					continue;
				}
				URI sentinel = URI.createURI("platform:/resource" + sentinelPath(e.getKey()) + "/");
				URI target = URI.createFileURI(e.getValue().getAbsolutePath() + File.separator);
				uriMap.put(sentinel, target);
				addedKeys.add(sentinel);
			}

			Resource genResource = resourceSet.getResource(URI.createFileURI(genmodelFile.getAbsolutePath()), true);
			GenModel genModel = (GenModel) genResource.getContents().get(0);
			EcoreUtil.resolveAll(resourceSet);

			// Override the Eclipse-workspace directories with our routed per-type locations.
			for (String type : outputs.keySet()) {
				if (isStandard(type)) {
					setDirectory(genModel, type, sentinelPath(type));
				}
			}
			if (genModel.isDynamicTemplates() && !EMFPlugin.IS_ECLIPSE_RUNNING) {
				if (ignoreDynamicTemplates) {
					genModel.setDynamicTemplates(false);
					if (warnings != null) {
						warnings.accept(genmodelFile.getName() + " sets dynamicTemplates=\"true\"; ignored, as asked"
								+ " (ignoreDynamicTemplates): generating from the precompiled templates"
								+ (genModel.getTemplateDirectory() == null ? ""
										: ", not from templateDirectory=\"" + genModel.getTemplateDirectory() + "\"")
								+ ".");
					}
				} else {
					dynamicTemplates = new DynamicTemplates(resourceSet.getURIConverter());
					templateDirectory = genModel.getTemplateDirectory();
				}
			}
			genModel.setCanGenerate(true);
			// On the genmodel, not only on the generator's options: EMF's GenModelGeneratorAdapterFactory copies the
			// genmodel's forceOverwrite into the options whenever the generator initializes, which it does again
			// when generation starts, so an option set beforehand is overwritten and the genmodel's value wins.
			// EMF's own headless Generator application sets it here for the same reason.
			genModel.setForceOverwrite(forceOverwrite);
			genModel.setValidateModel(false);

			Diagnostic consistency = genModel.diagnose();
			if (consistency.getSeverity() == Diagnostic.ERROR) {
				throw new GenerationException("GenModel failed its consistency check:\n" + format(consistency));
			}

			Generator generator = dynamicTemplates == null ? new Generator()
					: new DynamicTemplates.CompilingGenerator(dynamicTemplates);
			// Without a descriptor the generator finds no adapter and silently
			// produces nothing.
			if (generatorAdapterFactories == null || generatorAdapterFactories.isEmpty()) {
				generator.getAdapterFactoryDescriptorRegistry().addDescriptor(GenModelPackage.eNS_URI,
						GenModelGeneratorAdapterFactory.DESCRIPTOR);
			} else {
				ClassLoader engineLoader = GenerationEngine.class.getClassLoader();
				ClassLoader loader = engineLoader;
				if (generatorClasspath != null && !generatorClasspath.isEmpty()) {
					factoryLoader = new URLClassLoader(urls(generatorClasspath), engineLoader);
					loader = factoryLoader;
				}
				for (String factory : generatorAdapterFactories) {
					generator.getAdapterFactoryDescriptorRegistry().addDescriptor(GenModelPackage.eNS_URI,
							descriptor(factory.trim(), loader, generatorClasspath));
				}
			}
			generator.setInput(genModel);
			generator.getOptions().resourceSet = resourceSet;
			// And on the options, for a factory that does not copy it from the genmodel.
			generator.getOptions().forceOverwrite = forceOverwrite;

			// Compile every dynamic template before anything is written, so a template that does not compile leaves
			// the output as it was.
			if (generator instanceof DynamicTemplates.CompilingGenerator) {
				List<Object> types = new ArrayList<Object>();
				for (String type : outputs.keySet()) {
					types.add(projectTypeConstant(type));
				}
				((DynamicTemplates.CompilingGenerator) generator).prepare(types);
			}

			// Snapshot the output tree so we can report exactly which files the
			// generator wrote (created or modified) — the generator itself returns
			// only a diagnostic, not a file list.
			Map<String, Long> before = new HashMap<String, Long>();
			for (File dir : outputs.values()) {
				snapshot(dir, before);
			}

			for (String type : outputs.keySet()) {
				Diagnostic result = generator.generate(genModel, projectTypeConstant(type), new BasicMonitor());
				if (result.getSeverity() == Diagnostic.ERROR) {
					throw new GenerationException("EMF generation failed for project type " + type + ":\n"
							+ format(result));
				}
			}

			List<String> generatedFiles = new ArrayList<String>();
			for (File dir : outputs.values()) {
				collectGenerated(dir, before, generatedFiles);
			}
			Collections.sort(generatedFiles);
			List<String> empty = new ArrayList<String>();
			for (String path : generatedFiles) {
				if (new File(path).length() == 0) {
					empty.add(path);
				}
			}
			if (!empty.isEmpty()) {
				throw new GenerationException(empty.size() + " generated file(s) are empty, which a template does"
						+ " when it has no class to run, as when a precompiled template class named by a generator"
						+ " adapter could not be loaded. Empty:\n  " + String.join("\n  ", empty));
			}
			List<String> notOverwritten = new ArrayList<String>();
			for (String path : generatedFiles) {
				String name = new File(path).getName();
				if (name.startsWith(".") && name.endsWith(".new") && name.length() > ".new".length() + 1) {
					notOverwritten.add(new File(new File(path).getParentFile(),
							name.substring(1, name.length() - ".new".length())).getPath());
				}
			}
			if (!notOverwritten.isEmpty() && warnings != null) {
				warnings.accept(notOverwritten.size() + " generated file(s) are read-only and were left as they"
						+ " were, since forceOverwrite is off; the new content of each is beside it, as .<name>.new:\n  "
						+ String.join("\n  ", notOverwritten));
			}
			return generatedFiles;
		} catch (IOException e) {
			throw new GenerationException("Could not prepare to compile the dynamic templates: " + e, e);
		} catch (DynamicTemplates.Failure e) {
			// Thrown from inside the generator (as early as setInput, which initializes the adapter factories),
			// and always before the first file is written.
			throw dynamicTemplatesFailed(genmodelFile, templateDirectory, e);
		} finally {
			if (dynamicTemplates != null) {
				dynamicTemplates.close();
			}
			for (URI key : addedKeys) {
				uriMap.remove(key);
			}
			if (factoryLoader != null) {
				try {
					factoryLoader.close();
				} catch (IOException ignore) {
					// best effort
				}
			}
		}
	}

	private static GenerationException dynamicTemplatesFailed(File genmodelFile, String templateDirectory,
			DynamicTemplates.Failure failure) {
		return new GenerationException(genmodelFile.getName() + " sets dynamicTemplates=\"true\""
				+ (templateDirectory == null ? "" : " (templateDirectory=\"" + templateDirectory + "\")")
				+ ", so its templates are compiled here, as Eclipse would compile them. " + failure.getMessage()
				+ "\nNothing has been written. To generate from the precompiled templates instead, set"
				+ " ignoreDynamicTemplates (emf.ignoreDynamicTemplates).", failure);
	}

	/**
	 * The descriptor for the factory class {@code className}: its public static
	 * {@code DESCRIPTOR} if it declares one, otherwise one that instantiates it.
	 */
	private static GeneratorAdapterFactory.Descriptor descriptor(String className, ClassLoader loader,
			List<String> generatorClasspath) throws GenerationException {
		Class<?> type;
		try {
			type = Class.forName(className, true, loader);
		} catch (ClassNotFoundException | LinkageError e) {
			throw new GenerationException("Generator adapter factory " + className + " could not be loaded ("
					+ e + "). Add the jar that holds it as a dependency of the plugin, or name its jar or class "
					+ "directory in generatorClasspath" + (generatorClasspath == null || generatorClasspath.isEmpty()
							? "" : " (searched " + generatorClasspath + ")")
					+ ".", e);
		}
		if (!GeneratorAdapterFactory.class.isAssignableFrom(type)) {
			throw new GenerationException("Generator adapter factory " + className + " is not a "
					+ GeneratorAdapterFactory.class.getName() + " as the plugin loads it. Either it is not one, or "
					+ "its jar bundles its own copy of EMF codegen; load it from a jar that does not.");
		}
		// Only a DESCRIPTOR the class declares itself. getField would also find an inherited one, and a factory
		// extending EMF's inherits EMF's DESCRIPTOR, which creates EMF's factory and not the one named.
		try {
			Field field = type.getDeclaredField("DESCRIPTOR");
			int modifiers = field.getModifiers();
			if (Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers)
					&& GeneratorAdapterFactory.Descriptor.class.isAssignableFrom(field.getType())) {
				return (GeneratorAdapterFactory.Descriptor) field.get(null);
			}
		} catch (NoSuchFieldException | IllegalAccessException noDescriptor) {
			// no usable DESCRIPTOR of its own: fall back to the constructor
		}
		final java.lang.reflect.Constructor<?> constructor;
		try {
			constructor = type.getConstructor();
		} catch (NoSuchMethodException e) {
			throw new GenerationException("Generator adapter factory " + className + " has neither a public "
					+ "static DESCRIPTOR nor a public no-argument constructor.", e);
		}
		return new GeneratorAdapterFactory.Descriptor() {
			public GeneratorAdapterFactory createAdapterFactory() {
				try {
					return (GeneratorAdapterFactory) constructor.newInstance();
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException("could not create generator adapter factory " + className, e);
				}
			}
		};
	}

	private static URL[] urls(List<String> classpath) throws GenerationException {
		URL[] urls = new URL[classpath.size()];
		for (int i = 0; i < urls.length; i++) {
			File element = new File(classpath.get(i)).getAbsoluteFile();
			if (!element.exists()) {
				throw new GenerationException("generatorClasspath element does not exist: " + element);
			}
			try {
				urls[i] = element.toURI().toURL();
			} catch (MalformedURLException e) {
				throw new GenerationException("generatorClasspath element is not a valid location: " + element, e);
			}
		}
		return urls;
	}

	/** Records absolute path → lastModified for every file under {@code dir}. */
	private static void snapshot(File dir, Map<String, Long> into) {
		File[] children = dir.listFiles();
		if (children == null) {
			return;
		}
		for (File child : children) {
			if (child.isDirectory()) {
				snapshot(child, into);
			} else {
				into.put(child.getAbsolutePath(), Long.valueOf(child.lastModified()));
			}
		}
	}

	/** Collects files under {@code dir} that are new or whose mtime changed vs {@code before}. */
	private static void collectGenerated(File dir, Map<String, Long> before, List<String> out) {
		File[] children = dir.listFiles();
		if (children == null) {
			return;
		}
		for (File child : children) {
			if (child.isDirectory()) {
				collectGenerated(child, before, out);
			} else {
				Long previous = before.get(child.getAbsolutePath());
				if (previous == null || previous.longValue() != child.lastModified()) {
					out.add(child.getAbsolutePath());
				}
			}
		}
	}

	/** The per-type workspace sentinel path the genmodel's directory is pointed at. */
	private static String sentinelPath(String type) {
		return OUTPUT_SENTINEL + "-" + type.toLowerCase();
	}

	/** Points the genmodel's directory for {@code type} at {@code sentinelPath}. */
	private static void setDirectory(GenModel genModel, String type, String sentinelPath) throws GenerationException {
		if (MODEL.equals(type)) {
			genModel.setModelDirectory(sentinelPath);
		} else if (EDIT.equals(type)) {
			genModel.setEditDirectory(sentinelPath);
		} else if (EDITOR.equals(type)) {
			genModel.setEditorDirectory(sentinelPath);
		} else if (TESTS.equals(type)) {
			genModel.setTestsDirectory(sentinelPath);
		} else {
			throw new GenerationException("Unknown project type '" + type + "' (expected MODEL, EDIT, EDITOR or TESTS)");
		}
	}

	/**
	 * {@code type} as the engine keys it: one of the four EMF project types, in any case,
	 * as its upper-case name, or another project type's full name as given.
	 */
	private static String normalizedType(String type) throws GenerationException {
		String trimmed = type.trim();
		String upper = trimmed.toUpperCase();
		if (isStandard(upper)) {
			return upper;
		}
		if (trimmed.indexOf('.') > 0) {
			return trimmed;
		}
		throw new GenerationException("Unknown project type '" + trimmed + "' (expected MODEL, EDIT, EDITOR, TESTS"
				+ " or another project type's full name, such as org.example.codegen.ApplicationProject)");
	}

	private static boolean isStandard(String type) {
		return MODEL.equals(type) || EDIT.equals(type) || EDITOR.equals(type) || TESTS.equals(type);
	}

	/** The project type EMF's generator is given: EMF's constant for the four, otherwise the name itself. */
	private static String projectTypeConstant(String type) throws GenerationException {
		if (!isStandard(type)) {
			return type;
		}
		if (MODEL.equals(type)) {
			return GenBaseGeneratorAdapter.MODEL_PROJECT_TYPE;
		} else if (EDIT.equals(type)) {
			return GenBaseGeneratorAdapter.EDIT_PROJECT_TYPE;
		} else if (EDITOR.equals(type)) {
			return GenBaseGeneratorAdapter.EDITOR_PROJECT_TYPE;
		} else if (TESTS.equals(type)) {
			return GenBaseGeneratorAdapter.TESTS_PROJECT_TYPE;
		}
		throw new GenerationException("Unknown project type '" + type + "' (expected MODEL, EDIT, EDITOR or TESTS)");
	}

	private static void addMapping(Map<URI, URI> uriMap, List<URI> addedKeys, String sourceUri, URI targetUri) {
		URI key = URI.createURI(sourceUri);
		uriMap.put(key, targetUri);
		addedKeys.add(key);
	}

	private static URI jarModelURI(String jarResource) throws GenerationException {
		URL url = EcorePackage.class.getResource(jarResource);
		if (url == null) {
			throw new GenerationException("Could not locate " + jarResource
					+ " on the classpath (is org.eclipse.emf.ecore a plugin dependency?)");
		}
		return URI.createURI(url.toString());
	}

	private static String format(Diagnostic diagnostic) {
		StringBuilder sb = new StringBuilder();
		format(diagnostic, sb, "");
		return sb.toString();
	}

	private static void format(Diagnostic diagnostic, StringBuilder sb, String indent) {
		if (diagnostic.getSeverity() != Diagnostic.OK && diagnostic.getMessage() != null) {
			sb.append(indent).append(diagnostic.getMessage()).append('\n');
		}
		for (Diagnostic child : diagnostic.getChildren()) {
			format(child, sb, indent + "  ");
		}
	}
}
