package cz.kso.fabric.numismatics.exceptions;

import cz.kso.fabric.common.exceptions.FabricRuntimeException;
import cz.kso.fabric.common.exceptions.annotations.HttpException;

@HttpException(status = 413)
public class BackupTooLargeException extends FabricRuntimeException {

    public BackupTooLargeException(String format, Object... args) {
        super(format, args);
    }
}
