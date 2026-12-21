package cz.kso.fabric.numismatics.exceptions;

public class BadRequestException extends RuntimeException {

    public BadRequestException() {
        super();
    }

    public BadRequestException(String format, Object... args) {
        super(String.format(format, args));
    }
}
