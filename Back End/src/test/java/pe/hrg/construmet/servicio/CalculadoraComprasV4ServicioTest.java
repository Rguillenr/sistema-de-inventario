package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalculadoraComprasV4ServicioTest {
    @Test
    void reutilizaPrimeroElInventarioMasAvanzadoYNoCuentaLaMismaUnidadDosVeces() {
        Map<Integer,BigDecimal> demanda = Map.of(2, new BigDecimal("6"), 4, new BigDecimal("4"));
        Map<Integer,BigDecimal> stock = Map.of(0, new BigDecimal("5"), 2, new BigDecimal("2"));

        List<CalculadoraComprasV4Servicio.AsignacionWip> usado = CalculadoraComprasV4Servicio.asignarWip(stock, demanda);

        assertEquals(new BigDecimal("3"), CalculadoraComprasV4Servicio.unidadesPendientes(0, demanda, usado));
        assertEquals(new BigDecimal("8"), CalculadoraComprasV4Servicio.unidadesPendientes(2, demanda, usado));
        assertEquals(new BigDecimal("4"), CalculadoraComprasV4Servicio.unidadesPendientes(4, demanda, usado));
    }

    @Test
    void lasUnidadesDeStockNoPuedenReducirLaDemandaMasAllaDeLoProgramado() {
        Map<Integer,BigDecimal> demanda = Map.of(1, new BigDecimal("3"));
        List<CalculadoraComprasV4Servicio.AsignacionWip> usado = CalculadoraComprasV4Servicio.asignarWip(
                Map.of(3, new BigDecimal("9")), demanda);

        assertEquals(new BigDecimal("0"), CalculadoraComprasV4Servicio.unidadesPendientes(1, demanda, usado));
    }
}
