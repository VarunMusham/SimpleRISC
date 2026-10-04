package simplerisc.core;

/** A problem found while assembling: an error (program cannot run) or a warning. */
public final class Diagnostic {
    public enum Severity { ERROR, WARNING }

    public final Severity severity;
    /** 1-based line number. */
    public final int line;
    /** 0-based column range [startCol, endCol) inside the line. */
    public final int startCol, endCol;
    public final String message;

    public Diagnostic(Severity severity, int line, int startCol, int endCol, String message) {
        this.severity = severity;
        this.line = line;
        this.startCol = startCol;
        this.endCol = Math.max(endCol, startCol + 1);
        this.message = message;
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    @Override
    public String toString() {
        return (isError() ? "error" : "warning") + " (line " + line + "): " + message;
    }
}
