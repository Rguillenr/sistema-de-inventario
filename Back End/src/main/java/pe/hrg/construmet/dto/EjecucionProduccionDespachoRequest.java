package pe.hrg.construmet.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record EjecucionProduccionDespachoRequest(
        @NotNull Long idLote,
        @NotNull Long idModelo,
        @NotNull Long idDetallePedido,
        @NotNull @Positive @Digits(integer = 12, fraction = 0) BigDecimal cantidad,
        @NotBlank @Size(max = 120) String claveIdempotencia,
        Boolean esPrueba,
        @Size(max = 1000) String observacion,
        Long idUsuario) { }
