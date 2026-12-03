package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PlanProduccionCrearPlanRequest(String codigo, String descripcion, String prioridad, LocalDate fechaInicio,
                                   LocalDate fechaObjetivo, Integer secuencia, String observacion,
                                   List<PlanProduccionOrdenRequest> ordenes) {
    }
