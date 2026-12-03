package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class TrabajadorServicioTest {
    private final TrabajadorJpaRepositorio trabajadores = mock(TrabajadorJpaRepositorio.class);
    private final TrabajadorServicio servicio = new TrabajadorServicio(trabajadores);

    @Test void validaCamposObligatoriosSinConsultarLaBase(){
        assertThrows(IllegalArgumentException.class,()->servicio.crear(new TrabajadorServicio.TrabajadorComando(" ",null,"Ana","Perez",null,"MECANIZADO","ACTIVO",null,null,null)));
        verifyNoInteractions(trabajadores);
    }

    @Test void validaAreaDelEsquemaNuevo(){
        assertThrows(IllegalArgumentException.class,()->servicio.crear(new TrabajadorServicio.TrabajadorComando("OP-1",null,"Ana","Perez",null,"PLANTA","ACTIVO",null,null,null)));
        verifyNoInteractions(trabajadores);
    }

    @Test void validaEstadoLaboralDelEsquemaNuevo(){
        assertThrows(IllegalArgumentException.class,()->servicio.crear(new TrabajadorServicio.TrabajadorComando("OP-1",null,"Ana","Perez",null,"MECANIZADO","EN PLANILLA",null,null,null)));
        verifyNoInteractions(trabajadores);
    }
}
