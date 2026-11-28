package com.humanfactor.modelforge;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import junit.framework.TestCase;

/**
 * Shared scaffolding for the generation tests: a per-test temporary {@link #work} directory (named after the
 * concrete test) that is recursively deleted in {@code tearDown}.
 */
public abstract class GenerationTestBase extends TestCase {

	/** The per-test temporary working directory, created before each test and deleted after. */
	protected Path work;

	@Override
	protected void setUp() throws Exception {
		work = Files.createTempDirectory("modelforge-test-" + getClass().getSimpleName() + "-");
	}

	@Override
	protected void tearDown() throws Exception {
		deleteRecursively(work);
	}

	/** Best-effort recursive delete of a temp tree (deepest-first); no-op if {@code dir} is null or absent. */
	protected static void deleteRecursively(Path dir) throws Exception {
		if (dir == null || !Files.exists(dir)) {
			return;
		}
		try (Stream<Path> walk = Files.walk(dir)) {
			walk.sorted(Comparator.reverseOrder()).forEach(p -> {
				try {
					Files.delete(p);
				} catch (Exception ignore) {
					// best-effort temp cleanup
				}
			});
		}
	}
}
