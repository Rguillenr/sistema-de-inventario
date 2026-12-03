package pe.hrg.construmet.comun;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

public class RecursoNoEncontradoException extends RuntimeException {
    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
