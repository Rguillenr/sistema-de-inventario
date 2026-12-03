package pe.hrg.construmet.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record PedidoLineaRequest(
        @NotNull Long idProducto,
        @NotNull Long idModelo,
        @NotNull @Positive @Digits(integer = 12, fraction = 0) BigDecimal cantidad,
        @PositiveOrZero BigDecimal precioUnitario,
        @Size(max = 1000) String observacion,
        String descripcionConfiguracion,
        Boolean llevaComponentesEnsamblaje,
        List<PedidoComponenteRequest> componentesEnsamblaje) { }
