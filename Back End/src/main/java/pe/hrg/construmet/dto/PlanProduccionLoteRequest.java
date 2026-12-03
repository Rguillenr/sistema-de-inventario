package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PlanProduccionLoteRequest(String codigo, String observacion, BigDecimal cantidadStock, List<PlanProduccionAsignacionRequest> asignaciones) {
    }
