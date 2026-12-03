package pe.hrg.construmet.servicio;

import java.math.BigDecimal;

public record EditarMovimientoInventarioCommand(BigDecimal cantidad, String referencia, String observacion) {
}
