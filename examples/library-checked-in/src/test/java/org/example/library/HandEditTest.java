package org.example.library;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * BookImpl.getTitle() is a hand edit, marked @generated NOT, so generating the model again keeps it. CI proves
 * that: it regenerates in place (-Demf.checkStaleness=false), runs this test, and checks that src/main/java is
 * unchanged.
 */
class HandEditTest {

	@Test
	void aBookWithNoTitleIsUntitled() {
		assertEquals("(untitled)", LibraryFactory.eINSTANCE.createBook().getTitle());
	}

	@Test
	void aTitledBookKeepsItsTitle() {
		Book book = LibraryFactory.eINSTANCE.createBook();
		book.setTitle("The Dispossessed");
		assertEquals("The Dispossessed", book.getTitle());
	}
}
