package com.humanfactor.modelforge;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import org.eclipse.emf.codegen.ecore.generator.AbstractGeneratorAdapter;
import org.eclipse.emf.codegen.ecore.generator.Generator;
import org.eclipse.emf.codegen.ecore.generator.GeneratorAdapter;
import org.eclipse.emf.codegen.ecore.genmodel.GenModel;
import org.eclipse.emf.codegen.jet.JETCompiler;
import org.eclipse.emf.codegen.jet.JETEmitter;
import org.eclipse.emf.codegen.jet.JETException;
import org.eclipse.emf.codegen.jet.JETMark;
import org.eclipse.emf.codegen.util.GIFEmitter;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.URIConverter;

/**
 * Compiles a genmodel's dynamic templates outside Eclipse, as EMF compiles them inside one, and gives each generator
 * adapter the compiled classes.
 *
 * <p>
 * <b>Why this is needed.</b> With {@code dynamicTemplates} set, EMF's adapters skip their precompiled template classes
 * and leave each {@link JETEmitter} to compile its template from the adapter's template path, whose first entry is the
 * genmodel's {@code templateDirectory}. {@code JETEmitter} compiles only when {@code EMFPlugin.IS_ECLIPSE_RUNNING}, so
 * outside Eclipse every template generates an empty string.
 * </p>
 *
 * <p>
 * <b>What this does instead.</b> {@link CompilingGenerator} sees every adapter before it generates. For each one it
 * takes the adapter's own template path and emitter descriptors, the same two things {@code JETEmitter} would have
 * used, maps the path's {@code platform:} entries through the URI converter, compiles each template with
 * {@link JETCompiler} and the JDK's compiler (or ECJ, which the plugin carries, when Maven runs on a JRE), and fills
 * the adapter's emitter cache with emitters that run the compiled classes. It then turns the generator's
 * {@code dynamicTemplates} option off, which is what keeps that cache: with the option on, EMF's
 * {@code preGenerate} empties it so that templates are recompiled. The genmodel itself is not changed.
 * </p>
 *
 * <p>
 * The same goes for an adapter's {@code .gif} inputs, which EMF also looks up on the template path, and for the merge
 * rules, which EMF looks up in the template directory.
 * </p>
 *
 * <p>
 * <b>Names.</b> A compiled template keeps its {@code jet} directive's package and class. When the class loader already
 * has a class of that name, which it does for every EMF template, an underscore is appended, as EMF's own
 * {@code JETEmitter} does in the IDE: {@code Editor} becomes {@code Editor_}. The directive's names are withheld from
 * {@code JETCompiler} while it parses and set on the skeleton afterwards, because {@code JETCompiler} validates them
 * through JDT, which outside Eclipse throws for want of a workspace.
 * </p>
 *
 * <p>
 * Everything is compiled before anything is written (see {@link CompilingGenerator#prepare}), so a template that does
 * not compile fails the run with the template's name and the compiler's message and leaves the output as it was.
 * </p>
 */
final class DynamicTemplates implements AutoCloseable {

	/** System property choosing the Java compiler: {@code javac} (the default when there is one) or {@code ecj}. */
	static final String COMPILER_PROPERTY = "emf.codegen.templateCompiler";

	private static final String MERGE_RULES = "emf-merge.xml";

	/** Thrown from inside the generator, where only an unchecked exception gets out; the engine reports it. */
	static final class Failure extends RuntimeException {
		private static final long serialVersionUID = 1L;

		Failure(String message, Throwable cause) {
			super(message, cause);
		}
	}

	/**
	 * A {@link Generator} that gives every adapter compiled templates before it generates.
	 */
	static final class CompilingGenerator extends Generator {

		private final DynamicTemplates templates;
		private final List<Object[]> pending = new ArrayList<Object[]>();
		private final Set<GeneratorAdapter> seen = java.util.Collections
				.newSetFromMap(new IdentityHashMap<GeneratorAdapter, Boolean>());
		private boolean initialized;

		CompilingGenerator(DynamicTemplates templates) {
			this.templates = templates;
		}

		@Override
		protected Collection<GeneratorAdapter> getAdapters(Object object) {
			Collection<GeneratorAdapter> adapters = super.getAdapters(object);
			for (GeneratorAdapter adapter : adapters) {
				if (seen.add(adapter)) {
					pending.add(new Object[] {object, adapter});
				}
			}
			if (initialized) {
				compilePending();
			}
			return adapters;
		}

		@Override
		protected void initialize() {
			super.initialize();
			// GenModelGeneratorAdapterFactory has just copied the genmodel's dynamicTemplates here. Left on, every
			// preGenerate would empty the emitter caches filled below, so that JETEmitter could compile templates it
			// cannot compile outside Eclipse.
			getOptions().dynamicTemplates = false;
			templates.mergeRules(getOptions(), getInput());
			initialized = true;
			compilePending();
		}

		/**
		 * Compiles the templates of every adapter that will generate {@code projectTypes} for the input, before
		 * anything is written. Adapters met later, if any, are compiled when they are met.
		 */
		void prepare(Collection<Object> projectTypes) {
			for (Object projectType : projectTypes) {
				canGenerate(getInput(), projectType);
			}
			initialize();
		}

		private void compilePending() {
			if (!pending.isEmpty()) {
				List<Object[]> batch = new ArrayList<Object[]>(pending);
				pending.clear();
				templates.install(batch);
			}
		}
	}

	private final URIConverter uriConverter;
	private final Path workDirectory;
	private final List<URLClassLoader> loaders = new ArrayList<URLClassLoader>();
	private final Map<String, Method> compiled = new HashMap<String, Method>();
	private final Set<String> classNames = new HashSet<String>();
	private int batches;
	private int templateCount;

	DynamicTemplates(URIConverter uriConverter) throws IOException {
		this.uriConverter = uriConverter;
		this.workDirectory = Files.createTempDirectory("modelforge-dynamic-templates-");
	}

	/** How many templates were compiled, in how many compiler runs. */
	String summary() {
		return templateCount + " template(s) in " + batches + " compiler run(s)";
	}

	/** One template to compile, for one class loader. */
	private static final class Unit {
		final String key;
		final String[] templatePath;
		final String templatePathName;
		final ClassLoader loader;
		String sourceFile;
		String className;
		String methodName;

		Unit(String key, String[] templatePath, String templatePathName, ClassLoader loader) {
			this.key = key;
			this.templatePath = templatePath;
			this.templatePathName = templatePathName;
			this.loader = loader;
		}
	}

	/** What one adapter needs. */
	private static final class Need {
		final AbstractGeneratorAdapter adapter;
		final String[] templatePath;
		final String[] templatePathNames;
		final String[] gifInputs;

		Need(AbstractGeneratorAdapter adapter, String[] templatePath, String[] templatePathNames, String[] gifInputs) {
			this.adapter = adapter;
			this.templatePath = templatePath;
			this.templatePathNames = templatePathNames;
			this.gifInputs = gifInputs;
		}
	}

	void install(List<Object[]> objectsAndAdapters) {
		List<Need> needs = new ArrayList<Need>();
		Map<String, Unit> units = new LinkedHashMap<String, Unit>();
		for (Object[] pair : objectsAndAdapters) {
			if (!(pair[1] instanceof AbstractGeneratorAdapter)) {
				continue;
			}
			AbstractGeneratorAdapter adapter = (AbstractGeneratorAdapter) pair[1];
			Object[] descriptors = (Object[]) invoke(adapter, pair[0], "getJETEmitterDescriptors");
			if (descriptors == null) {
				continue;
			}
			String[] rawPath = (String[]) invoke(adapter, pair[0], "getTemplatePath");
			String[] templatePath = normalize(rawPath);
			String[] names = new String[descriptors.length];
			for (int i = 0; i < descriptors.length; i++) {
				if (descriptors[i] == null) {
					continue;
				}
				names[i] = (String) field(descriptors[i], "templatePathName");
				String key = key(templatePath, names[i], adapter.getClass().getClassLoader());
				if (!compiled.containsKey(key) && !units.containsKey(key)) {
					units.put(key, new Unit(key, templatePath, names[i], adapter.getClass().getClassLoader()));
				}
			}
			String[] gifInputs = (String[]) invoke(adapter, pair[0], "getInputPathNames");
			needs.add(new Need(adapter, templatePath, names, gifInputs));
		}

		Map<ClassLoader, List<Unit>> byLoader = new LinkedHashMap<ClassLoader, List<Unit>>();
		for (Unit unit : units.values()) {
			List<Unit> list = byLoader.get(unit.loader);
			if (list == null) {
				list = new ArrayList<Unit>();
				byLoader.put(unit.loader, list);
			}
			list.add(unit);
		}
		for (Map.Entry<ClassLoader, List<Unit>> entry : byLoader.entrySet()) {
			compile(entry.getKey(), entry.getValue());
		}

		for (Need need : needs) {
			JETEmitter[] emitters = new JETEmitter[need.templatePathNames.length];
			for (int i = 0; i < emitters.length; i++) {
				if (need.templatePathNames[i] == null) {
					continue;
				}
				Method method = compiled.get(key(need.templatePath, need.templatePathNames[i],
						need.adapter.getClass().getClassLoader()));
				JETEmitter emitter = new JETEmitter(need.templatePath, need.templatePathNames[i],
						need.adapter.getClass().getClassLoader());
				emitter.setMethod(method);
				emitters[i] = emitter;
			}
			setField(need.adapter, "jetEmitters", emitters);
			if (need.gifInputs != null) {
				GIFEmitter[] gifs = new GIFEmitter[need.gifInputs.length];
				for (int i = 0; i < gifs.length; i++) {
					String found = need.gifInputs[i] == null ? null : JETCompiler.find(need.templatePath, need.gifInputs[i]);
					if (found != null) {
						gifs[i] = new GIFEmitter(found);
					}
				}
				setField(need.adapter, "gifEmitters", gifs);
			}
		}
	}

	/** Sets the merge rules from the genmodel's template directory, which EMF cannot read outside Eclipse. */
	void mergeRules(Generator.Options options, Object input) {
		@SuppressWarnings("deprecation")
		String[] legacy = options.templatePath;
		if (legacy != null || !(input instanceof GenModel)) {
			return;
		}
		String directory = ((GenModel) input).getTemplateDirectory();
		if (directory == null || directory.isEmpty()) {
			return;
		}
		String location = directory.indexOf(':') == -1 ? URI.createPlatformResourceURI(directory, true).toString()
				: directory;
		String found = JETCompiler.find(normalize(new String[] {location}), MERGE_RULES);
		if (found != null) {
			options.mergeRulesURI = found;
		}
	}

	private void compile(ClassLoader parent, List<Unit> units) {
		int batch = ++batches;
		Path sources = workDirectory.resolve("src-" + batch);
		Path classes = workDirectory.resolve("classes-" + batch);
		List<File> files = new ArrayList<File>();
		Set<String> batchNames = new HashSet<String>();
		Unit current = null;
		try {
			Files.createDirectories(classes);
			for (Unit unit : units) {
				current = unit;
				HeadlessJETCompiler jet = new HeadlessJETCompiler(unit.templatePath, unit.templatePathName);
				jet.parse();
				List<String> errors = new ArrayList<String>();
				for (JETException problem : jet.problems()) {
					if (problem.getStatus() != null && problem.getStatus().getSeverity() == org.eclipse.core.runtime.IStatus.ERROR) {
						errors.add(problem.getMessage());
					}
				}
				if (!errors.isEmpty()) {
					throw new Failure("The dynamic template " + describe(unit) + " does not compile:\n  "
							+ String.join("\n  ", errors), null);
				}
				String packageName = jet.packageName == null ? "" : jet.packageName.trim();
				String simpleName = jet.className == null || jet.className.trim().isEmpty() ? "CLASS"
						: jet.className.trim();
				while (taken(parent, qualified(packageName, simpleName), batchNames)) {
					simpleName += "_";
				}
				jet.getSkeleton().setPackageName(packageName);
				jet.getSkeleton().setClassName(simpleName);
				unit.className = qualified(packageName, simpleName);
				unit.methodName = jet.getSkeleton().getMethodName();
				batchNames.add(unit.className);
				StringWriter java = new StringWriter();
				jet.generate(java);
				Path source = sources.resolve(unit.className.replace('.', '/') + ".java");
				Files.createDirectories(source.getParent());
				Files.write(source, java.toString().getBytes(StandardCharsets.UTF_8));
				unit.sourceFile = source.toString();
				files.add(source.toFile());
			}
		} catch (JETException e) {
			throw new Failure("The dynamic template " + describe(current) + " could not be read or parsed: "
					+ e.getMessage(), e);
		} catch (RuntimeException e) {
			if (e instanceof Failure) {
				throw e;
			}
			// JETCompiler reports some malformed templates (an unclosed scriptlet in an include, for one) by an
			// assertion from deep inside JDT, which names no template.
			throw new Failure("The dynamic template " + describe(current) + " could not be parsed: " + e, e);
		} catch (IOException e) {
			throw new Failure("Could not write the compiled dynamic templates under " + workDirectory + ": " + e, e);
		}

		JavaCompiler compiler = compiler();
		DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<JavaFileObject>();
		boolean success;
		try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, Locale.ROOT,
				StandardCharsets.UTF_8)) {
			List<String> options = new ArrayList<String>();
			options.add("-classpath");
			options.add(classpath(parent));
			options.add("-d");
			options.add(classes.toString());
			options.add("-encoding");
			options.add("UTF-8");
			options.add("-nowarn");
			options.add("-proc:none");
			// For the JVM that loads the classes: ECJ otherwise writes class files for the newest Java it knows.
			options.add("--release");
			options.add(String.valueOf(Runtime.version().feature()));
			success = Boolean.TRUE.equals(compiler.getTask(null, fileManager, diagnostics, options, null,
					fileManager.getJavaFileObjectsFromFiles(files)).call());
		} catch (IOException e) {
			throw new Failure("Could not close the Java compiler's file manager: " + e, e);
		}
		if (!success) {
			StringBuilder message = new StringBuilder("The Java compiled from dynamic templates does not compile ("
					+ compiler.getClass().getName() + "):");
			for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
				if (d.getKind() == Diagnostic.Kind.ERROR) {
					message.append("\n  ").append(templateOf(units, d.getSource())).append(", line ")
							.append(d.getLineNumber()).append(" of the Java generated from it, which includes its")
							.append(" include files: ").append(d.getMessage(Locale.ROOT));
				}
			}
			throw new Failure(message.toString(), null);
		}

		URLClassLoader loader;
		try {
			loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, parent);
		} catch (java.net.MalformedURLException e) {
			throw new Failure("Could not load the compiled dynamic templates from " + classes + ": " + e, e);
		}
		loaders.add(loader);
		for (Unit unit : units) {
			Method method = null;
			try {
				Class<?> type = loader.loadClass(unit.className);
				for (Method candidate : type.getDeclaredMethods()) {
					if (candidate.getName().equals(unit.methodName)) {
						method = candidate;
						break;
					}
				}
			} catch (ClassNotFoundException | LinkageError e) {
				throw new Failure("The compiled dynamic template " + unit.templatePathName + " did not load as "
						+ unit.className + ": " + e, e);
			}
			if (method == null) {
				throw new Failure("The compiled dynamic template " + unit.templatePathName + " (" + unit.className
						+ ") has no method " + unit.methodName, null);
			}
			compiled.put(unit.key, method);
			classNames.add(unit.className);
			templateCount++;
		}
	}

	private boolean taken(ClassLoader parent, String className, Set<String> batchNames) {
		if (batchNames.contains(className) || classNames.contains(className)) {
			return true;
		}
		try {
			Class.forName(className, false, parent);
			return true;
		} catch (ClassNotFoundException | LinkageError e) {
			return false;
		}
	}

	private static String templateOf(List<Unit> units, JavaFileObject source) {
		if (source != null) {
			for (Unit unit : units) {
				if (new File(source.toUri()).getPath().equals(unit.sourceFile)) {
					return unit.templatePathName + " (as " + unit.className + ")";
				}
			}
		}
		return String.valueOf(source);
	}

	private static String describe(Unit unit) {
		return unit == null ? "(none yet)"
				: unit.templatePathName + " (template path " + java.util.Arrays.toString(unit.templatePath) + ")";
	}

	private static String qualified(String packageName, String simpleName) {
		return packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
	}

	private static String key(String[] templatePath, String templatePathName, ClassLoader loader) {
		return String.join("\n", templatePath) + "\n" + templatePathName + "\n" + System.identityHashCode(loader);
	}

	/**
	 * The template path with each entry mapped to a location a {@link java.net.URL} can open. A {@code platform:}
	 * entry left unmapped is refused: EMF would fall through to the next entry without a word, which for the
	 * template directory means generating from EMF's own templates.
	 */
	String[] normalize(String[] templatePath) {
		String[] result = new String[templatePath.length];
		for (int i = 0; i < templatePath.length; i++) {
			URI uri = URI.createURI(templatePath[i]);
			URI normalized = uriConverter.normalize(uri.hasTrailingPathSeparator() ? uri : uri.appendSegment(""));
			if (normalized.isPlatform()) {
				throw new Failure("The template path entry " + templatePath[i] + " is not mapped to a location this"
						+ " build can read. Outside Eclipse there is no workspace to resolve it against: add a"
						+ " uriMappings entry from " + (uri.isPlatformResource() && uri.segmentCount() > 1
								? "platform:/resource/" + uri.segment(1) + "/" : uri.toString())
						+ " to the project's directory. A mapping applies to everything under it only when both"
						+ " URIs end in /.", null);
			}
			result[i] = normalized.toString();
		}
		return result;
	}

	private static JavaCompiler compiler() {
		String choice = System.getProperty(COMPILER_PROPERTY, "");
		JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
		if (javac != null && !"ecj".equalsIgnoreCase(choice)) {
			return javac;
		}
		try {
			return (JavaCompiler) Class.forName("org.eclipse.jdt.internal.compiler.tool.EclipseCompiler", true,
					DynamicTemplates.class.getClassLoader()).getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException | LinkageError e) {
			throw new Failure("Compiling dynamic templates needs a Java compiler: this JVM has no system compiler"
					+ " (it is a JRE) and ECJ (org.eclipse.jdt:ecj) could not be loaded: " + e, e);
		}
	}

	/** Every class path entry {@code loader} sees, for the Java compiler. */
	private static String classpath(ClassLoader loader) {
		Set<String> entries = new LinkedHashSet<String>();
		List<ClassLoader> chain = new ArrayList<ClassLoader>();
		for (ClassLoader l = loader; l != null; l = l.getParent()) {
			chain.add(0, l);
		}
		for (ClassLoader l : chain) {
			if (l instanceof URLClassLoader) {
				for (URL url : ((URLClassLoader) l).getURLs()) {
					if ("file".equals(url.getProtocol())) {
						try {
							entries.add(new File(url.toURI()).getPath());
						} catch (URISyntaxException | IllegalArgumentException e) {
							entries.add(url.getPath());
						}
					}
				}
			}
		}
		String javaClassPath = System.getProperty("java.class.path", "");
		for (String entry : javaClassPath.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
			if (!entry.isEmpty()) {
				entries.add(entry);
			}
		}
		return String.join(File.pathSeparator, entries);
	}

	/** Calls a no-argument method an adapter declares or inherits, with {@code generatingObject} set to {@code object}. */
	private static Object invoke(AbstractGeneratorAdapter adapter, Object object, String name) {
		Method method = findMethod(adapter.getClass(), name);
		if (method == null) {
			return null;
		}
		Object previous = field(adapter, "generatingObject");
		setField(adapter, "generatingObject", object);
		try {
			method.setAccessible(true);
			return method.invoke(adapter);
		} catch (InvocationTargetException e) {
			throw new Failure("Asking " + adapter.getClass().getName() + " for " + name + " failed: " + e.getCause(),
					e.getCause());
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Failure("Could not call " + name + " on " + adapter.getClass().getName()
					+ " (this EMF version may not have it): " + e, e);
		} finally {
			setField(adapter, "generatingObject", previous);
		}
	}

	private static Method findMethod(Class<?> type, String name) {
		for (Class<?> t = type; t != null; t = t.getSuperclass()) {
			try {
				return t.getDeclaredMethod(name);
			} catch (NoSuchMethodException e) {
				// keep looking
			}
		}
		return null;
	}

	private static Object field(Object target, String name) {
		Field field = findField(target.getClass(), name);
		try {
			field.setAccessible(true);
			return field.get(target);
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Failure("Could not read " + name + " on " + target.getClass().getName() + ": " + e, e);
		}
	}

	private static void setField(Object target, String name, Object value) {
		Field field = findField(target.getClass(), name);
		try {
			field.setAccessible(true);
			field.set(target, value);
		} catch (IllegalAccessException | RuntimeException e) {
			throw new Failure("Could not set " + name + " on " + target.getClass().getName() + ": " + e, e);
		}
	}

	private static Field findField(Class<?> type, String name) {
		for (Class<?> t = type; t != null; t = t.getSuperclass()) {
			try {
				return t.getDeclaredField(name);
			} catch (NoSuchFieldException e) {
				// keep looking
			}
		}
		throw new Failure("No field " + name + " on " + type.getName() + " (this EMF version may not have it)", null);
	}

	@Override
	public void close() {
		for (URLClassLoader loader : loaders) {
			try {
				loader.close();
			} catch (IOException ignore) {
				// best effort
			}
		}
		try {
			Files.walkFileTree(workDirectory, new SimpleFileVisitor<Path>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
					Files.delete(file);
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
					Files.delete(dir);
					return FileVisitResult.CONTINUE;
				}
			});
		} catch (IOException ignore) {
			// best effort: it is a temporary directory
		}
	}

	/**
	 * A {@link JETCompiler} that does not hand the {@code jet} directive's package and class to JDT, which validates
	 * them against an Eclipse workspace that does not exist here. They are set on the skeleton after parsing.
	 */
	private static final class HeadlessJETCompiler extends JETCompiler {

		String packageName;
		String className;

		HeadlessJETCompiler(String[] templatePath, String templatePathName) throws JETException {
			super(templatePath, templatePathName);
		}

		@Override
		public void handleDirective(String directive, JETMark start, JETMark stop, Map<String, String> attributes)
				throws JETException {
			if ("jet".equals(directive)) {
				Map<String, String> withoutNames = new HashMap<String, String>(attributes);
				packageName = withoutNames.remove("package");
				className = withoutNames.remove("class");
				super.handleDirective(directive, start, stop, withoutNames);
				return;
			}
			super.handleDirective(directive, start, stop, attributes);
		}

		List<JETException> problems() {
			return problemListener.getProblems();
		}
	}
}
