package pe.hrg.construmet.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RegistrarRecepcionCommand(LocalDate fecha, String numeroDocumento, String claveIdempotencia,
                                        BigDecimal cantidad,
                                        BigDecimal precioUnitario, String observacion) {
}
