package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EjecucionProduccionV4ServicioTest {
    @Test
    void limitaLaCantidadAlInsumoMasRestrictivoDelBom() {
        BigDecimal maximo = EjecucionProduccionV4Servicio.maximoProducible(
                Map.of(1L, new BigDecimal("8"), 2L, new BigDecimal("11")),
                Map.of(1L, new BigDecimal("2"), 2L, new BigDecimal("3")));

        assertEquals(0, maximo.compareTo(new BigDecimal("3")));
    }

    @Test
    void redondeaHaciaAbajoUnidadesEnterasConSaldoDecimal() {
        BigDecimal maximo = EjecucionProduccionV4Servicio.maximoProducible(
                Map.of(1L, new BigDecimal("6.9")),
                Map.of(1L, new BigDecimal("1")));

        assertEquals(0, maximo.compareTo(new BigDecimal("6")));
    }

    @Test
    void insumoSinSaldoDisponibleLimitaLaProduccionACero() {
        BigDecimal maximo = EjecucionProduccionV4Servicio.maximoProducible(
                Map.of(1L, new BigDecimal("6")),
                Map.of(1L, BigDecimal.ONE, 2L, BigDecimal.ONE));

        assertEquals(0, maximo.compareTo(BigDecimal.ZERO));
    }

    @Test
    void rechazaConsumoBomNoPositivo() {
        assertThrows(IllegalArgumentException.class, () ->
                EjecucionProduccionV4Servicio.maximoProducible(
                        Map.of(1L, new BigDecimal("6")),
                        Map.of(1L, BigDecimal.ZERO)));
    }

    @Test
    void ensamblajeDistribuyePorSecuenciaYProrrateaHorasSinPerderTotal() {
        List<EjecucionProduccionV4Servicio.ParteLote> partes = EjecucionProduccionV4Servicio.repartirPorSecuencia(
                new BigDecimal("5"),
                List.of(
                        new EjecucionProduccionV4Servicio.SaldoLote(20, 2, new BigDecimal("4")),
                        new EjecucionProduccionV4Servicio.SaldoLote(10, 1, new BigDecimal("3"))),
                new BigDecimal("7"));

        assertEquals(2, partes.size());
        assertEquals(10L, partes.get(0).idLote());
        assertEquals(0, partes.get(0).cantidad().compareTo(new BigDecimal("3")));
        assertEquals(0, partes.get(0).horas().compareTo(new BigDecimal("4.2000")));
        assertEquals(20L, partes.get(1).idLote());
        assertEquals(0, partes.get(1).cantidad().compareTo(new BigDecimal("2")));
        assertEquals(0, partes.get(1).horas().compareTo(new BigDecimal("2.8000")));
        assertEquals(0, partes.stream().map(EjecucionProduccionV4Servicio.ParteLote::horas)
                .reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(new BigDecimal("7")));
    }

    @Test
    void noDistribuyeMasQueElSaldoDeLotes() {
        assertThrows(IllegalArgumentException.class, () ->
                EjecucionProduccionV4Servicio.repartirPorSecuencia(
                        new BigDecimal("5"),
                        List.of(new EjecucionProduccionV4Servicio.SaldoLote(10, 1, new BigDecimal("4"))),
                        BigDecimal.ONE));
    }

    @Test
    void stockConObjetivoEnsambladoConservaLaFasePintadoIntermedia() {
        boolean conservarPintado = EjecucionProduccionV4Servicio.debeGuardarFase(
                "STOCK", "ENSAMBLADO", "PINTADO", 3, 4);

        assertEquals(true, conservarPintado);
    }

    @Test
    void pedidoConservaLaFaseFinalDePinturaSiNoLlevaEnsamblaje() {
        boolean conservarEnsamblado = EjecucionProduccionV4Servicio.debeGuardarFase(
                "PEDIDO", null, "ENSAMBLADO", 3, Integer.MAX_VALUE);

        assertEquals(true, conservarEnsamblado);
    }
}
