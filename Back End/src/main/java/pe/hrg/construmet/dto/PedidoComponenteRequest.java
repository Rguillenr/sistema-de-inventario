package pe.hrg.construmet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PedidoComponenteRequest(Long idInventarioEnsamblaje,BigDecimal cantidadPorUnidad){}
