package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import pe.hrg.construmet.logica.reglas.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Servicio de aplicaciÃ³n que expone el motor de reglas de producciÃ³n.
 *
 * <p>Puede ser consultado por controladores o servicios existentes sin modificar su
 * lÃ³gica transaccional interna. Implementa un estilo de programaciÃ³n lÃ³gica sobre
 * hechos y reglas del dominio.</p>
 */
@Service
public class MotorReglasProduccionServicio {

    private final MotorReglas motor = new MotorReglas();

    public MotorReglasProduccionServicio() {
        registrarReglas();
    }

    private void registrarReglas() {
        motor.agregarRegla(ReglasProduccion.OP_PUEDE_INICIARSE);
        motor.agregarRegla(ReglasProduccion.OP_YA_TIENE_AVANCES);
        motor.agregarRegla(ReglasProduccion.LOTE_COMPLETADO);
        motor.agregarRegla(ReglasProduccion.PEDIDO_COMPLETADO);
        motor.agregarRegla(ReglasProduccion.INVENTARIO_BAJO_MINIMO);
        motor.agregarRegla(ReglasProduccion.PRIORIZAR_PRODUCCION);
    }

    /**
     * EvalÃºa si una OP puede iniciarse basÃ¡ndose en hechos.
     * No modifica la base de datos; solo infiere conocimiento.
     *
     * @param estadoOp        estado actual de la OP (ej. "PROGRAMADA")
     * @param contadorAvances nÃºmero de avances registrados
     * @return mapa con los hechos inferidos (incluye {@code puede.iniciar.op} y {@code recomendacion})
     */
    public Map<String, Object> evaluarInicioOP(String estadoOp, Integer contadorAvances) {
        motor.reiniciar();
        motor.agregarHecho("estado.op", estadoOp);
        motor.agregarHecho("avances.contador", contadorAvances);
        motor.ejecutar();
        return motor.obtenerEstado();
    }

    /**
     * EvalÃºa si un lote estÃ¡ completado.
     */
    public Map<String, Object> evaluarLote(BigDecimal cantidadProgramada, BigDecimal cantidadAvanzada) {
        motor.reiniciar();
        motor.agregarHecho("lote.cantidad_programada", cantidadProgramada);
        motor.agregarHecho("lote.cantidad_avanzada", cantidadAvanzada);
        motor.ejecutar();
        return motor.obtenerEstado();
    }

    /**
     * EvalÃºa si un pedido estÃ¡ completamente atendido.
     */
    public Map<String, Object> evaluarPedido(Boolean tieneLineasPendientes) {
        motor.reiniciar();
        motor.agregarHecho("pedido.tiene_lineas_pendientes", tieneLineasPendientes);
        motor.ejecutar();
        return motor.obtenerEstado();
    }

    /**
     * EvalÃºa si un artÃ­culo de inventario estÃ¡ por debajo del mÃ­nimo.
     */
    public Map<String, Object> evaluarInventario(BigDecimal stockActual, BigDecimal stockMinimo) {
        motor.reiniciar();
        motor.agregarHecho("inventario.stock_actual", stockActual);
        motor.agregarHecho("inventario.stock_minimo", stockMinimo);
        motor.ejecutar();
        return motor.obtenerEstado();
    }

    /**
     * EvaluaciÃ³n encadenada: dado el estado de OP, avances e inventario,
     * infiere recomendaciones combinando varias reglas (forward chaining).
     */
    public Map<String, Object> evaluarEscenarioCompleto(
            String estadoOp, Integer contadorAvances,
            BigDecimal stockActual, BigDecimal stockMinimo) {

        motor.reiniciar();
        motor.agregarHecho("estado.op", estadoOp);
        motor.agregarHecho("avances.contador", contadorAvances);
        motor.agregarHecho("inventario.stock_actual", stockActual);
        motor.agregarHecho("inventario.stock_minimo", stockMinimo);
        motor.ejecutar();
        return motor.obtenerEstado();
    }
}