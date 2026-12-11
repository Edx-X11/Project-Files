package io.github.edxx11.rbi.cli;

/** A mistake in how a command was typed. the RBI Archive prints the message and exits with code 2. */
public final class UsageException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public UsageException(String message) {
        super(message);
    }
}
