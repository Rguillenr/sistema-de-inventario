package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record InventarioEnsamblajeModeloRequest(@NotBlank @Size(max = 60) String codigo, @NotBlank @Size(max = 160) String nombre,
                                @Size(max = 500) String descripcion, @NotNull List<@Valid InventarioEnsamblajeModeloComponenteRequest> componentes) { }
