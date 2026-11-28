package com.humanfactor.modelforge;

/**
 * Thrown by {@link GenerationEngine} when generation cannot proceed or the EMF
 * generator reports an {@code ERROR} diagnostic.
 */
public class GenerationException extends Exception {

	private static final long serialVersionUID = 1L;

	public GenerationException(String message) {
		super(message);
	}

	public GenerationException(String message, Throwable cause) {
		super(message, cause);
	}
}
