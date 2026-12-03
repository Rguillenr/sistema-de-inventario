package pe.hrg.construmet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record EntregaConsumibleRequest(
        @NotNull Long idTrabajador,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4) BigDecimal cantidad,
        @NotBlank @Size(max = 80) String claveIdempotencia,
        @NotBlank @Size(max = 500) String descripcion) {
}
