package org.example.library.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.eclipse.emf.edit.provider.IItemLabelProvider;
import org.example.library.Book;
import org.example.library.LibraryFactory;
import org.junit.jupiter.api.Test;

/** The generated item providers label model objects, reading their type names from the generated plugin.properties. */
class LabelTest {

	@Test
	void labelsABookWithItsTypeAndTitle() {
		Book book = LibraryFactory.eINSTANCE.createBook();
		book.setTitle("The Dispossessed");

		LibraryItemProviderAdapterFactory adapters = new LibraryItemProviderAdapterFactory();
		IItemLabelProvider labels = (IItemLabelProvider) adapters.adapt(book, IItemLabelProvider.class);

		assertEquals("Book The Dispossessed", labels.getText(book));
	}
}
