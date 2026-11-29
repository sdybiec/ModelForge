package org.example.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** generate-all generated both versions, side by side, each in its own package with its own namespace URI. */
class VersionsTest {

	@Test
	void bothVersionsAreGenerated() {
		assertEquals("http://www.example.org/library/1.0", org.example.library.v1.LibraryPackage.eNS_URI);
		assertEquals("http://www.example.org/library/2.0", org.example.library.v2.LibraryPackage.eNS_URI);
		assertNotEquals(org.example.library.v1.LibraryPackage.eINSTANCE, org.example.library.v2.LibraryPackage.eINSTANCE);
	}

	@Test
	void onlyVersion2HasAnIsbn() {
		org.example.library.v2.Book book = org.example.library.v2.LibraryFactory.eINSTANCE.createBook();
		book.setIsbn("978-0-06-051275-3");
		assertEquals("978-0-06-051275-3", book.getIsbn());

		assertNotNull(org.example.library.v2.LibraryPackage.Literals.BOOK.getEStructuralFeature("isbn"));
		assertNull(org.example.library.v1.LibraryPackage.Literals.BOOK.getEStructuralFeature("isbn"));
	}
}
