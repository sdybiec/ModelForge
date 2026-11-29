package org.example.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Map;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.example.library.util.LibraryResourceFactoryImpl;
import org.junit.jupiter.api.Test;

/** Uses the generated API: build a library, save it as XMI, and load it back. */
class LibraryRoundTripTest {

	@Test
	void savesAndLoadsALibrary() throws Exception {
		LibraryFactory factory = LibraryFactory.eINSTANCE;
		Library library = factory.createLibrary();
		library.setName("City Library");
		Writer writer = factory.createWriter();
		writer.setName("Ursula K. Le Guin");
		Book book = factory.createBook();
		book.setTitle("The Dispossessed");
		book.setCategory(BookCategory.SCIENCE_FICTION);
		book.setAuthor(writer); // the opposite end, writer.getBooks(), is kept in step
		library.getWriters().add(writer);
		library.getBooks().add(book);

		assertSame(book, writer.getBooks().get(0));
		assertEquals(100, factory.createBook().getPages(), "the .ecore's default value");

		// Save with the generated resource factory, then load into a fresh resource set.
		Resource saved = newResourceSet().createResource(URI.createURI("city.library"));
		saved.getContents().add(library);
		ByteArrayOutputStream xmi = new ByteArrayOutputStream();
		saved.save(xmi, Map.of());

		Resource loaded = newResourceSet().createResource(URI.createURI("copy.library"));
		loaded.load(new ByteArrayInputStream(xmi.toByteArray()), Map.of());

		Library copy = (Library) loaded.getContents().get(0);
		assertEquals("City Library", copy.getName());
		Book copiedBook = copy.getBooks().get(0);
		assertEquals("The Dispossessed", copiedBook.getTitle());
		assertEquals(BookCategory.SCIENCE_FICTION, copiedBook.getCategory());
		assertEquals("Ursula K. Le Guin", copiedBook.getAuthor().getName());
	}

	/** A resource set that reads and writes *.library files with the generated factory. */
	private static ResourceSet newResourceSet() {
		ResourceSet resources = new ResourceSetImpl();
		resources.getResourceFactoryRegistry().getExtensionToFactoryMap().put("library", new LibraryResourceFactoryImpl());
		resources.getPackageRegistry().put(LibraryPackage.eNS_URI, LibraryPackage.eINSTANCE);
		return resources;
	}
}
