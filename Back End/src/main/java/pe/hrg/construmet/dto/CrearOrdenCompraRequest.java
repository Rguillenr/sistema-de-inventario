package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CrearOrdenCompraRequest(
        @DecimalMin("1") Long idPedido,
        @NotNull @DecimalMin("1") Long idProveedor,
        @NotBlank @Size(max = 50) String codigo,
        @NotNull LocalDate fecha,
        @Size(max = 500) String observacion,
        @NotEmpty @Size(max = 200) List<@Valid LineaRequest> detalles) {

    public record LineaRequest(
            @DecimalMin("1") Long idInventario,
            @DecimalMin("1") Long idInventarioEnsamblaje,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 15, fraction = 4)
            BigDecimal cantidad,
            @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 6) BigDecimal precioEstimado,
            @Size(max = 250) String observacion) {
    }
}
