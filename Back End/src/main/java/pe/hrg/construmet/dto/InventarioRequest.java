package pe.hrg.construmet.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record InventarioRequest(
        @NotBlank @Size(max = 50) String codigo,
        @NotBlank @Size(max = 200) String nombre,
        @NotBlank @Size(max = 50) String tipo,
        @NotBlank @Size(max = 100) String familia,
        @NotBlank @Size(max = 100) String categoria,
        @Size(max = 100) String subcategoria,
        @NotBlank @Size(max = 20) String unidad,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 11, fraction = 4)
        BigDecimal metrosPorUnidad,
        @NotNull @DecimalMin("0") @Digits(integer = 15, fraction = 4) BigDecimal stockMinimo,
        @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 6) BigDecimal precioUnitario) {
}
