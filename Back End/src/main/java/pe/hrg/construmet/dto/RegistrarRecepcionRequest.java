package pe.hrg.construmet.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RegistrarRecepcionRequest(
        @NotNull LocalDate fecha,
        @Size(max = 60) String numeroDocumento,
        @NotBlank @Size(max = 80) String claveIdempotencia,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4)
        BigDecimal cantidad,
        @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 6) BigDecimal precioUnitario,
        @Size(max = 500) String observacion) {
}
