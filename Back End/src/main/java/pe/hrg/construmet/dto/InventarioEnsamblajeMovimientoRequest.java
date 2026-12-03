package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record InventarioEnsamblajeMovimientoRequest(@NotBlank String tipo,
                                    @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal cantidad,
                                    @NotBlank @Size(max = 80) String claveIdempotencia,
                                    @Size(max = 500) String observacion) {
    }
