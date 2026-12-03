package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;

import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.*;

class SimulacionCapacidadServicioTest {
    @Test
    void simulacionLeeTiemposActualesDelCatalogoYNoLaCopiaDeLaOp() {
        var planes = mock(PlanProduccionServicio.class);
        var tiempoAntiguo = new PlanProduccionServicio.TiempoPlanVista(7L, "ENSAMBLAJE",
                BigDecimal.valueOf(3), BigDecimal.valueOf(60), 1, BigDecimal.valueOf(48));
        var orden = new PlanProduccionServicio.OrdenVista(7L, 42L, "SKU-42", "Producto", "NORMAL",
                BigDecimal.valueOf(20), BigDecimal.ZERO, BigDecimal.ZERO, "PROGRAMADA", List.of(),
                List.of(tiempoAntiguo), List.of(), List.of());
        var plan = new PlanProduccionServicio.PlanDetalle(5L, "PMP-2026-527", "Prueba", "NORMAL",
                LocalDate.now(), LocalDate.now(), 1, "EN_PROCESO", null, List.of(), List.of(orden));
        when(planes.obtener(5L)).thenReturn(plan);
        when(planes.tiemposActualesProducto(42L)).thenReturn(Map.of("ENSAMBLAJE", BigDecimal.valueOf(2)));
        var servicio = new SimulacionCapacidadServicio(planes);
        var capacidades = List.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO")
                .stream().map(etapa -> new SimulacionCapacidadServicio.CapacidadEtapa(etapa, 1, BigDecimal.valueOf(48))).toList();

        var resultado = servicio.simular(5L, new SimulacionCapacidadServicio.SimulacionComando(BigDecimal.valueOf(48), capacidades));

        var ensamblaje = resultado.etapas().stream().filter(e -> e.etapa().equals("ENSAMBLAJE")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("40.00"), ensamblaje.horasHombreEstimadas());
        assertEquals(BigDecimal.ZERO.setScale(2), ensamblaje.horasExtraTotales());
        verify(planes).tiemposActualesProducto(42L);
    }

    @Test
    void calculaHorasExtraTotalesYPersonalAdicionalComoAlternativas() {
        var cargas = Map.of("HABILITADO", BigDecimal.valueOf(200));
        var capacidades = new HashMap<String, SimulacionCapacidadServicio.CapacidadEtapa>();
        for (String etapa : List.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO"))
            capacidades.put(etapa, new SimulacionCapacidadServicio.CapacidadEtapa(etapa, 2, BigDecimal.valueOf(48)));
        var resultado = SimulacionCapacidadServicio.calcular(3L, cargas, capacidades, BigDecimal.valueOf(48));
        assertTrue(resultado.requiereHorasExtraOPersonalAdicional());
        var habilitacion = resultado.etapas().getFirst();
        assertEquals(new BigDecimal("104.00"), habilitacion.horasExtraTotales());
        assertEquals(3, habilitacion.trabajadoresAdicionales());
    }

    @Test
    void sinPersonalCalculaCuantasPersonasHacenFalta() {
        var cargas = Map.of("HABILITADO", BigDecimal.valueOf(24));
        var capacidades = new HashMap<String, SimulacionCapacidadServicio.CapacidadEtapa>();
        for (String etapa : List.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO"))
            capacidades.put(etapa, new SimulacionCapacidadServicio.CapacidadEtapa(etapa, 0, BigDecimal.valueOf(48)));
        var resultado = SimulacionCapacidadServicio.calcular(1L, cargas, capacidades, BigDecimal.valueOf(48));
        assertEquals(new BigDecimal("24.00"), resultado.etapas().getFirst().horasExtraTotales());
        assertEquals(1, resultado.etapas().getFirst().trabajadoresAdicionales());
    }
}
