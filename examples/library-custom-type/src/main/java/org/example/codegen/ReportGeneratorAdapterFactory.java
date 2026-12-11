package org.example.codegen;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;

import org.eclipse.emf.codegen.ecore.genmodel.GenClass;
import org.eclipse.emf.codegen.ecore.genmodel.GenModel;
import org.eclipse.emf.codegen.ecore.genmodel.GenPackage;
import org.eclipse.emf.codegen.ecore.genmodel.generator.GenBaseGeneratorAdapter;
import org.eclipse.emf.codegen.ecore.genmodel.generator.GenModelGeneratorAdapterFactory;
import org.eclipse.emf.common.notify.Adapter;
import org.eclipse.emf.common.util.Diagnostic;
import org.eclipse.emf.common.util.Monitor;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.URIConverter;

/**
 * Generates {@link #PROJECT_TYPE}: a report listing the model's classes, written to {@code REPORT.txt} in the
 * workspace directory {@code /library.report}, where a generator of a separate plug-in would write its project.
 */
public class ReportGeneratorAdapterFactory extends GenModelGeneratorAdapterFactory {

	/** The project type this factory adds. */
	public static final String PROJECT_TYPE = "org.example.codegen.ReportProject";

	@Override
	public Adapter createGenModelAdapter() {
		if (genModelGeneratorAdapter == null) {
			genModelGeneratorAdapter = new GenBaseGeneratorAdapter(this) {
				@Override
				public boolean canGenerate(Object object, Object projectType) {
					return PROJECT_TYPE.equals(projectType) && object instanceof GenModel;
				}

				@Override
				public Collection<?> getGenerateChildren(Object object, Object projectType) {
					return Collections.emptyList();
				}

				@Override
				public Diagnostic doGenerate(Object object, Object projectType, Monitor monitor) {
					StringBuilder report = new StringBuilder();
					for (GenPackage genPackage : ((GenModel) object).getGenPackages()) {
						for (GenClass genClass : genPackage.getGenClasses()) {
							report.append(genClass.getName()).append('\n');
						}
					}
					URI file = URI.createPlatformResourceURI("/library.report/REPORT.txt", true);
					try (OutputStream out = URIConverter.INSTANCE.createOutputStream(file)) {
						out.write(report.toString().getBytes(StandardCharsets.UTF_8));
					} catch (IOException e) {
						throw new IllegalStateException(e);
					}
					return Diagnostic.OK_INSTANCE;
				}
			};
		}
		return genModelGeneratorAdapter;
	}
}
