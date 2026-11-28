package com.humanfactor.modelforge;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.ToolProvider;

/**
 * In-process compile + load of freshly generated Java. It compiles a source tree with the JDK's own
 * {@link JavaCompiler} against <b>the test JVM's own runtime classpath</b> (which already carries EMF, so no
 * classpath has to be assembled), then hands back an isolated child classloader over the compiled output so
 * freshly generated packages load without colliding with anything on the parent classpath. No Maven fork, no
 * network — this closes the generate→compile→load loop.
 */
final class InProcessBuild {

	private InProcessBuild() {
	}

	/** The outcome of an in-process compile: success flag, human-readable diagnostics, and the class output dir. */
	static final class Result {
		final boolean success;
		final String diagnostics;
		final Path outputDir;

		Result(boolean success, String diagnostics, Path outputDir) {
			this.success = success;
			this.diagnostics = diagnostics;
			this.outputDir = outputDir;
		}
	}

	/** True when a JDK compiler is available; a JRE-only runtime has none (callers should skip, not fail). */
	static boolean compilerAvailable() {
		return ToolProvider.getSystemJavaCompiler() != null;
	}

	/** Compiles every {@code .java} under {@code sourceRoot} into {@code classesOut}, against the runtime classpath. */
	static Result compile(Path sourceRoot, Path classesOut) throws IOException {
		JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
		if (compiler == null) {
			return new Result(false, "no system Java compiler (running on a JRE?)", classesOut);
		}
		Files.createDirectories(classesOut);
		List<Path> sources = javaFilesUnder(sourceRoot);
		if (sources.isEmpty()) {
			return new Result(false, "no .java files under " + sourceRoot, classesOut);
		}
		DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<JavaFileObject>();
		StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8);
		try {
			fm.setLocation(StandardLocation.CLASS_OUTPUT, Arrays.asList(classesOut.toFile()));
			List<String> options = Arrays.asList("-classpath", runtimeClasspath(), "-encoding", "UTF-8");
			Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(
					sources.stream().map(Path::toFile).collect(Collectors.toList()));
			boolean ok = compiler.getTask(null, fm, diagnostics, options, null, units).call();
			return new Result(ok, formatDiagnostics(diagnostics), classesOut);
		} finally {
			fm.close();
		}
	}

	/** A child classloader over the compiled output; EMF references delegate to the test classloader. */
	static URLClassLoader loaderOver(Path classesOut) throws IOException {
		return new URLClassLoader(new URL[] { classesOut.toUri().toURL() }, InProcessBuild.class.getClassLoader());
	}

	static List<Path> javaFilesUnder(Path root) throws IOException {
		if (!Files.isDirectory(root)) {
			return new ArrayList<Path>();
		}
		try (Stream<Path> walk = Files.walk(root)) {
			return walk.filter(p -> p.getFileName().toString().endsWith(".java")).collect(Collectors.toList());
		}
	}

	private static String formatDiagnostics(DiagnosticCollector<JavaFileObject> diagnostics) {
		StringBuilder sb = new StringBuilder();
		for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
			sb.append(d.getKind()).append(": ");
			if (d.getSource() != null) {
				sb.append(d.getSource().getName()).append(':').append(d.getLineNumber()).append(' ');
			}
			sb.append(d.getMessage(null)).append('\n');
		}
		return sb.toString();
	}

	/**
	 * The classpath {@code javac} should compile against — the test JVM's own runtime classpath
	 * (EMF and the plugin's classes). Surefire may hand the JVM a single {@code surefirebooter} jar whose manifest {@code
	 * Class-Path} lists the real entries; expand that so {@code javac} sees the actual dependencies.
	 */
	static String runtimeClasspath() {
		String cp = System.getProperty("java.class.path");
		String[] entries = cp == null ? new String[0] : cp.split(File.pathSeparator);
		if (entries.length == 1 && entries[0].endsWith(".jar")) {
			String expanded = classPathFromManifest(Paths.get(entries[0]));
			if (expanded != null) {
				return expanded;
			}
		}
		return cp;
	}

	private static String classPathFromManifest(Path jar) {
		try (JarFile jf = new JarFile(jar.toFile())) {
			Manifest mf = jf.getManifest();
			if (mf == null) {
				return null;
			}
			String classPath = mf.getMainAttributes().getValue("Class-Path");
			if (classPath == null || classPath.trim().isEmpty()) {
				return null;
			}
			Path base = jar.toAbsolutePath().getParent();
			List<String> paths = new ArrayList<String>();
			for (String entry : classPath.trim().split("\\s+")) {
				if (entry.isEmpty()) {
					continue;
				}
				String resolved = null;
				try {
					URI uri = new URI(entry);
					if (uri.isAbsolute()) {
						resolved = Paths.get(uri).toString();
					}
				} catch (Exception notAUri) {
					// fall through to relative resolution
				}
				paths.add(resolved != null ? resolved : base.resolve(entry).toString());
			}
			return String.join(File.pathSeparator, paths);
		} catch (Exception e) {
			return null;
		}
	}
}
