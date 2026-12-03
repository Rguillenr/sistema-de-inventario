package pe.hrg.construmet.comun;
import pe.hrg.construmet.comun.ConflictoNegocioException;

public class ConflictoNegocioException extends RuntimeException {
    public ConflictoNegocioException(String mensaje) {
        super(mensaje);
    }
}
