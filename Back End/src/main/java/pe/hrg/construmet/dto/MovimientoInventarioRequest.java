package pe.hrg.construmet.dto;
import pe.hrg.construmet.modelo.TipoAjusteInventario;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record MovimientoInventarioRequest(
        @NotNull TipoAjusteInventario tipo,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4)
        BigDecimal cantidad,
        @NotBlank @Size(max = 80) String claveIdempotencia,
        @Size(max = 80) String referencia,
        @Size(max = 500) String observacion) {
}
