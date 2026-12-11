package org.example.codegen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The custom project type was generated, into the output directory its workspace directory is sent to. */
class ReportTest {

	@Test
	void theReportListsTheModelsClasses() throws Exception {
		Path report = Path.of("target", "report", "REPORT.txt");
		assertEquals(List.of("Library", "Writer", "Book"), Files.readAllLines(report, StandardCharsets.UTF_8));
	}
}
