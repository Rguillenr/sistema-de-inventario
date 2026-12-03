package pe.hrg.construmet.servicio;

import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EliminarPlanProduccionTest {
    private final ConsultaJpa db = mock(ConsultaJpa.class);
    private final PlanProduccionServicio servicio = new PlanProduccionServicio(db);

    @Test
    void retirarPmpParcialLiberaSaldoYConservaAvanceEnOpDesvinculada() {
        when(db.escalar(anyString(), eq(String.class), any(Object[].class))).thenReturn("EN_PROCESO");
        when(db.consultar(anyString(), any(ConsultaJpa.MapeadorFila.class), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("SELECT id_orden,id_producto,cantidad_programada"))
                return List.of(new PlanProduccionServicio.OrdenParaRetirar(71L, 32L, bd("10"), bd("0"), bd("0"), "EN_PROCESO"));
            if (sql.contains("SELECT id_lote,cantidad_programada,cantidad_stock_programada"))
                return List.of(new PlanProduccionServicio.LoteParaRetirar(91L, bd("10"), bd("0")));
            if (sql.contains("SELECT etapa,SUM(cantidad_procesada)"))
                return List.of(new PlanProduccionServicio.AvanceEtapaLote("HABILITADO", bd("4")));
            if (sql.contains("SELECT id_asignacion_lote,id_detalle,cantidad_asignada"))
                return List.of(new PlanProduccionServicio.AsignacionLoteExistente(13L, 21L, bd("10")));
            if (sql.contains("SELECT id_detalle,cantidad_asignada FROM asignacion_op_pedido"))
                return List.of(new PlanProduccionServicio.AsignacionOpExistente(21L, bd("10")));
            return List.of();
        });
        when(db.escalar(anyString(), eq(BigDecimal.class), any(Object[].class))).thenReturn(BigDecimal.ZERO);

        assertDoesNotThrow(() -> servicio.eliminar(9L));

        verify(db).ejecutar(contains("SET cantidad_programada=?,cantidad_stock_programada=?"), eq(bd("4")), eq(bd("0")), eq(91L));
        verify(db).ejecutar(contains("SET cantidad_asignada=? WHERE id_asignacion_lote=?"), eq(bd("4")), eq(13L));
        verify(db).ejecutar(contains("SET id_orden_maestra=NULL,cantidad_programada=?"), eq(bd("4")), eq(bd("0")), eq("EN_PROCESO"), eq(71L));
        verify(db).ejecutar(contains("SET estado='CANCELADO' WHERE id_orden_maestra=?"), eq(9L));
    }

    @Test
    void retirarPmpSinAvanceDesactivaLaOpYLiberaAsignaciones() {
        when(db.escalar(anyString(), eq(String.class), any(Object[].class))).thenReturn("PROGRAMADA");
        when(db.consultar(anyString(), any(ConsultaJpa.MapeadorFila.class), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            if (sql.contains("SELECT id_orden,id_producto,cantidad_programada"))
                return List.of(new PlanProduccionServicio.OrdenParaRetirar(71L, 32L, bd("10"), bd("0"), bd("0"), "PROGRAMADA"));
            if (sql.contains("SELECT id_lote,cantidad_programada,cantidad_stock_programada"))
                return List.of(new PlanProduccionServicio.LoteParaRetirar(91L, bd("10"), bd("0")));
            if (sql.contains("SELECT id_asignacion_lote,id_detalle,cantidad_asignada"))
                return List.of(new PlanProduccionServicio.AsignacionLoteExistente(13L, 21L, bd("10")));
            if (sql.contains("SELECT id_detalle,cantidad_asignada FROM asignacion_op_pedido"))
                return List.of(new PlanProduccionServicio.AsignacionOpExistente(21L, bd("10")));
            return List.of();
        });
        when(db.escalar(anyString(), eq(BigDecimal.class), any(Object[].class))).thenReturn(BigDecimal.ZERO);

        assertDoesNotThrow(() -> servicio.eliminar(9L));

        verify(db).ejecutar(contains("DELETE FROM asignacion_lote_pedido WHERE id_asignacion_lote=?"), eq(13L));
        verify(db).ejecutar(contains("SET activo=FALSE,estado='CANCELADA'"), eq(71L));
    }

    @Test
    void noRetiraUnPmpYaCancelado() {
        when(db.escalar(anyString(), eq(String.class), any(Object[].class))).thenReturn("CANCELADO");
        assertThrows(ConflictoNegocioException.class, () -> servicio.eliminar(9L));
        verify(db, never()).ejecutar(anyString(), any(Object[].class));
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
