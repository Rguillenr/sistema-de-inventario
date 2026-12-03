package pe.hrg.construmet.servicio;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class PlanProduccionServicioTest {
    private final PlanProduccionServicio servicio = new PlanProduccionServicio(mock(ConsultaJpa.class));

    @Test
    void permiteUnLoteInicialConAsignacionesDeVariosPedidos() {
        var lotes = List.of(new PlanProduccionServicio.LoteSolicitado("L-1", null, BigDecimal.ZERO,
                List.of(new PlanProduccionServicio.AsignacionLote(10L, new BigDecimal("6.00")),
                        new PlanProduccionServicio.AsignacionLote(11L, new BigDecimal("4.0")))));
        assertDoesNotThrow(() -> servicio.validarLotes(lotes,
                Map.of(10L, new BigDecimal("6.00"), 11L, new BigDecimal("4.0"))));
    }

    @Test
    void rechazaCrearLaOpConVariosLotesIniciales() {
        var lotes = List.of(
                new PlanProduccionServicio.LoteSolicitado("L-1", null, BigDecimal.ZERO,
                        List.of(new PlanProduccionServicio.AsignacionLote(10L, new BigDecimal("2.5")))),
                new PlanProduccionServicio.LoteSolicitado("L-2", null, BigDecimal.ZERO,
                        List.of(new PlanProduccionServicio.AsignacionLote(10L, new BigDecimal("3.5")))));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.validarLotes(lotes, Map.of(10L, new BigDecimal("6"))));
    }

    @Test
    void exigeQueLotesCubranExactamenteLaOp() {
        var lote = new PlanProduccionServicio.LoteSolicitado("L-1", null, BigDecimal.ZERO, List.of(new PlanProduccionServicio.AsignacionLote(10L, new BigDecimal("2"))));
        assertThrows(IllegalArgumentException.class, () -> servicio.validarLotes(List.of(lote), Map.of(10L, new BigDecimal("3"))));
    }

    @Test
    void impideAsignarAlLoteUnaLineaQueNoPerteneceALaOp() {
        var lote = new PlanProduccionServicio.LoteSolicitado("L-1", null, BigDecimal.ZERO, List.of(new PlanProduccionServicio.AsignacionLote(99L, BigDecimal.ONE)));
        assertThrows(IllegalArgumentException.class, () -> servicio.validarLotes(List.of(lote), Map.of(10L, BigDecimal.ONE)));
    }

    @Test
    void requiereUnLoteAunqueTodaLaCantidadSeaParaPedidos() {
        assertThrows(IllegalArgumentException.class,
                () -> servicio.validarLotes(null, Map.of(10L, BigDecimal.ONE)));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.validarLotes(List.of(), Map.of(10L, BigDecimal.ONE)));
    }

    @Test
    void creaAutomaticamenteUnLoteInicialQueCubreTodasLasLineasDeLaOp() {
        var asignaciones = Map.of(10L, new BigDecimal("3"), 11L, new BigDecimal("2"));
        var orden = new PlanProduccionServicio.OrdenSolicitada(25L, "NORMAL", "SERIE", BigDecimal.ZERO,
                List.of(new PlanProduccionServicio.AsignacionPedido(10L, new BigDecimal("3")),
                        new PlanProduccionServicio.AsignacionPedido(11L, new BigDecimal("2"))), List.of());

        var lotes = servicio.lotesIniciales(orden, asignaciones, BigDecimal.ZERO);

        assertDoesNotThrow(() -> servicio.validarLotes(lotes, asignaciones));
        org.junit.jupiter.api.Assertions.assertEquals(1, lotes.size());
        var porDetalle = lotes.get(0).asignaciones().stream().collect(java.util.stream.Collectors.toMap(
                PlanProduccionServicio.AsignacionLote::idDetalle, PlanProduccionServicio.AsignacionLote::cantidad));
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("3"), porDetalle.get(10L));
        org.junit.jupiter.api.Assertions.assertEquals(new BigDecimal("2"), porDetalle.get(11L));
    }
}
