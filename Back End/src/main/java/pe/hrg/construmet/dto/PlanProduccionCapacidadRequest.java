package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PlanProduccionCapacidadRequest(@NotNull String etapa, @NotNull Integer trabajadoresDisponibles) {
    }
