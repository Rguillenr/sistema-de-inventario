package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record InventarioEnsamblajeComponenteRequest(@NotNull @DecimalMin("1") Long idInventarioEnsamblaje,
                                    @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal cantidadPorUnidad,
                                    @Size(max = 250) String observacion) {
    }
