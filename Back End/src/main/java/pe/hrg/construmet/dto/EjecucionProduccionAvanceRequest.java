package pe.hrg.construmet.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record EjecucionProduccionAvanceRequest(
        @NotBlank String etapa,
        Long idLote,
        Long idModelo,
        String destino,
        String faseObjetivoStock,
        @NotNull @Positive @Digits(integer = 12, fraction = 0) BigDecimal cantidad,
        Long idTrabajador,
        Long idUsuario,
        @PositiveOrZero BigDecimal horas,
        @NotBlank @Size(max = 120) String claveIdempotencia,
        Boolean esPrueba,
        @Size(max = 1000) String observacion,
        Long idDetallePedido) { }
