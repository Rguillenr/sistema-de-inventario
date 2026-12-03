package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record PedidoRequest(
        @NotBlank @Size(max = 60) String codigo,
        @NotNull Long idCliente,
        @NotNull LocalDate fechaEmision,
        LocalDate fechaRequerimiento,
        @Size(max = 1000) String observacion,
        @NotEmpty List<@Valid PedidoLineaRequest> detalles) { }
