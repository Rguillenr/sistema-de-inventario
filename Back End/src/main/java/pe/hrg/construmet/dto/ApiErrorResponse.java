package pe.hrg.construmet.dto;

import java.time.Instant;

public record ApiErrorResponse(
        Instant momento,
        int estado,
        String error,
        String mensaje,
        String ruta) {
}
