package pe.hrg.construmet.persistencia;

import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ConsultaJpaTest {
    @Test
    void mapeaAliasYConvierteValoresDeUnaFilaJpa() {
        Tuple fila = mock(Tuple.class);
        TupleElement<?> elemento = mock(TupleElement.class);
        when(elemento.getAlias()).thenReturn("StockActual");
        when(fila.getElements()).thenReturn(List.of(elemento));
        doReturn(new BigDecimal("12.50")).when(fila).get(elemento);

        var mapeada = new ConsultaJpa.FilaJpa(fila);

        assertEquals(new BigDecimal("12.50"), mapeada.getBigDecimal("stockactual"));
        assertEquals("12.50", mapeada.getString("STOCKACTUAL"));
    }
}
