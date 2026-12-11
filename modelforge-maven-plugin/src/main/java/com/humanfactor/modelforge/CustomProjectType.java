package com.humanfactor.modelforge;

import java.io.File;

/**
 * A project type that a generator adapter factory adds, beyond EMF's {@code MODEL},
 * {@code EDIT}, {@code EDITOR} and {@code TESTS}: one entry of the {@code generate}
 * goal's {@code customProjectTypes}, written as
 *
 * <pre>
 * &lt;customProjectType&gt;
 *   &lt;name&gt;org.example.codegen.ApplicationProject&lt;/name&gt;
 *   &lt;workspaceDirectory&gt;/org.example.library.app&lt;/workspaceDirectory&gt;
 *   &lt;outputDirectory&gt;${project.basedir}/app&lt;/outputDirectory&gt;
 * &lt;/customProjectType&gt;
 * </pre>
 */
public class CustomProjectType {

	/** The project type's full name, as the generator adapter factory names it. */
	private String name;

	/**
	 * The workspace directory its adapters write to, as they would in Eclipse, such as
	 * {@code /org.example.library.app}: everything they write under it goes to
	 * {@link #outputDirectory}.
	 */
	private String workspaceDirectory;

	/** Where its files are written. */
	private File outputDirectory;

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getWorkspaceDirectory() {
		return workspaceDirectory;
	}

	public void setWorkspaceDirectory(String workspaceDirectory) {
		this.workspaceDirectory = workspaceDirectory;
	}

	public File getOutputDirectory() {
		return outputDirectory;
	}

	public void setOutputDirectory(File outputDirectory) {
		this.outputDirectory = outputDirectory;
	}
}
