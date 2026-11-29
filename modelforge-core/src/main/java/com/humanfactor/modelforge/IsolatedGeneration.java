package com.humanfactor.modelforge;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Runs {@link GenerationEngine#run} in a class loader that reloads EMF and the engine fresh from
 * the jars of a caller's class loader (for the Maven plugin, its own), with only the JDK as parent — so the generator's process-global EMF
 * statics ({@code URIConverter.URI_MAP}, package registries) are discarded with the loader after
 * each generation. This is what lets several genmodels be generated in one reactor (or the Maven
 * daemon) without cross-talk, and is shared by {@code generate} (one genmodel) and
 * {@code generate-all} (each genmodel in its own fresh loader).
 *
 * <p>Config crosses the loader boundary as JDK types only, so there is no cast conflict.
 */
public final class IsolatedGeneration {

	private IsolatedGeneration() {
	}

	/**
	 * @param pluginLoader   a {@link URLClassLoader} whose jars hold EMF and this engine; for the Maven plugin, its own
	 *                       class loader.
	 * @param genmodelPath   the {@code .genmodel} to generate from.
	 * @param outputs        project type -> output directory.
	 * @param forceOverwrite make read-only generated files writable and write them (see
	 *                       {@link GenerationEngine#run(String, Map, boolean, Map)}).
	 * @param uriMappings    extra {@code sourceURI -> targetURI} mappings (may be null).
	 * @return the paths written this run.
	 * @throws GenerationException      on any generation error (unwrapped from reflection).
	 * @throws IllegalStateException    if the plugin loader is not a {@link URLClassLoader}.
	 */
	public static List<String> run(ClassLoader pluginLoader, String genmodelPath, Map<String, String> outputs,
			boolean forceOverwrite, Map<String, String> uriMappings) throws GenerationException {
		return run(pluginLoader, genmodelPath, outputs, forceOverwrite, uriMappings, null, null);
	}

	/**
	 * As {@link #run(ClassLoader, String, Map, boolean, Map)}, generating through other generator adapter factories.
	 *
	 * @param factories        generator adapter factories to use in place of EMF's (may be null); see
	 *                         {@link GenerationEngine#run(String, Map, boolean, Map, List, List)}.
	 * @param factoryClasspath jars or class directories the factories load from (may be null).
	 */
	public static List<String> run(ClassLoader pluginLoader, String genmodelPath, Map<String, String> outputs,
			boolean forceOverwrite, Map<String, String> uriMappings, List<String> factories,
			List<String> factoryClasspath) throws GenerationException {
		return run(pluginLoader, genmodelPath, outputs, forceOverwrite, uriMappings, factories, factoryClasspath, false,
				null);
	}

	/**
	 * As {@link #run(ClassLoader, String, Map, boolean, Map, List, List)}, choosing how a genmodel with
	 * {@code dynamicTemplates} is generated.
	 *
	 * @param ignoreDynamicTemplates {@code false} compiles such a genmodel's templates before anything is written;
	 *                               {@code true} generates from the precompiled templates instead; see
	 *                               {@link GenerationEngine#run(String, Map, boolean, Map, List, List, boolean, Consumer)}.
	 * @param warnings               receives a warning when the attribute is ignored (may be null).
	 */
	public static List<String> run(ClassLoader pluginLoader, String genmodelPath, Map<String, String> outputs,
			boolean forceOverwrite, Map<String, String> uriMappings, List<String> factories,
			List<String> factoryClasspath, boolean ignoreDynamicTemplates, Consumer<String> warnings)
			throws GenerationException {
		if (!(pluginLoader instanceof URLClassLoader)) {
			throw new IllegalStateException("plugin class loader is not a URLClassLoader");
		}
		Map<String, String> mappings = uriMappings == null ? new LinkedHashMap<String, String>() : uriMappings;
		URL[] urls = ((URLClassLoader) pluginLoader).getURLs();
		ClassLoader jdkOnlyParent = ClassLoader.getSystemClassLoader().getParent();
		ClassLoader previousTccl = Thread.currentThread().getContextClassLoader();
		URLClassLoader isolated = new URLClassLoader(urls, jdkOnlyParent);
		try {
			Thread.currentThread().setContextClassLoader(isolated);
			Class<?> engine = isolated.loadClass(GenerationEngine.class.getName());
			Method run = engine.getMethod("run", String.class, Map.class, boolean.class, Map.class, List.class,
					List.class, boolean.class, Consumer.class);
			Object result = run.invoke(null, genmodelPath, outputs, forceOverwrite, mappings, factories,
					factoryClasspath, ignoreDynamicTemplates, warnings);
			@SuppressWarnings("unchecked")
			List<String> generated = (List<String>) result;
			return generated;
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			if (cause instanceof GenerationException) {
				throw (GenerationException) cause;
			}
			throw new GenerationException(cause.getMessage(), cause);
		} catch (ReflectiveOperationException e) {
			throw new GenerationException("could not invoke the generation engine in isolation: " + e.getMessage(), e);
		} finally {
			Thread.currentThread().setContextClassLoader(previousTccl);
			try {
				isolated.close();
			} catch (Exception ignore) {
				// best effort
			}
		}
	}
}
