package pe.hrg.construmet.servicio;
import pe.hrg.construmet.modelo.TipoAjusteInventario;


import java.math.BigDecimal;

public record RegistrarMovimientoCommand(
        TipoAjusteInventario tipo,
        BigDecimal cantidad,
        String claveIdempotencia,
        String referencia,
        String observacion) {
}
