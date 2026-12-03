package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record InventarioEnsamblajeItemRequest(@NotBlank @Size(max = 50) String codigo, @NotBlank @Size(max = 200) String nombre,
                              @NotBlank @Size(max = 80) String tipoComponente,
                              @Size(max = 1000) String especificaciones, @NotBlank @Size(max = 20) String unidad,
                              @NotNull @DecimalMin("0") BigDecimal stockMinimo,
                              @NotNull @DecimalMin("0") BigDecimal precioUnitario) {
    }
