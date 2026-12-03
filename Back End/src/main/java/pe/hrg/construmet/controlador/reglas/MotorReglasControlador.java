package pe.hrg.construmet.controlador.reglas;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pe.hrg.construmet.servicio.MotorReglasProduccionServicio;

/**
 * Controlador REST que expone el motor de reglas de programacion logica.
 *
 * <p>Endpoints de consulta de conocimiento (sin efectos transaccionales).</p>
 */
@RestController
@RequestMapping("/api/logica")
public class MotorReglasControlador {

    private final MotorReglasProduccionServicio motorReglas;

    public MotorReglasControlador(MotorReglasProduccionServicio motorReglas) {
        this.motorReglas = motorReglas;
    }

    /**
     * Evalua si una OP puede iniciarse segun su estado y contador de avances.
     *
     * @param estado    estado de la OP (ej. PROGRAMADA)
     * @param avances   cantidad de avances registrados
     * @return hechos inferidos por el motor
     */
    @GetMapping("/op/puede-iniciar")
    public ResponseEntity<Map<String, Object>> puedeIniciarOP(
            @RequestParam String estado,
            @RequestParam(defaultValue = "0") Integer avances) {

        Map<String, Object> inferencia = motorReglas.evaluarInicioOP(estado, avances);
        return ResponseEntity.ok(inferencia);
    }

    /**
     * Evalua si un lote esta completado segun cantidad programada y avanzada.
     *
     * @param programada cantidad programada del lote
     * @param avanzada   cantidad avanzada del lote
     * @return hechos inferidos por el motor
     */
    @GetMapping("/lote/completado")
    public ResponseEntity<Map<String, Object>> loteCompletado(
            @RequestParam BigDecimal programada,
            @RequestParam BigDecimal avanzada) {

        Map<String, Object> inferencia = motorReglas.evaluarLote(programada, avanzada);
        return ResponseEntity.ok(inferencia);
    }

    /**
     * Evalua si un pedido esta completamente atendido.
     *
     * @param lineasPendientes true si el pedido aun tiene lineas pendientes
     * @return hechos inferidos por el motor
     */
    @GetMapping("/pedido/completado")
    public ResponseEntity<Map<String, Object>> pedidoCompletado(
            @RequestParam(defaultValue = "false") Boolean lineasPendientes) {

        Map<String, Object> inferencia = motorReglas.evaluarPedido(lineasPendientes);
        return ResponseEntity.ok(inferencia);
    }

    /**
     * Evalua si un articulo de inventario esta por debajo del minimo.
     *
     * @param stockActual  stock actual del articulo
     * @param stockMinimo  stock minimo requerido
     * @return hechos inferidos por el motor
     */
    @GetMapping("/inventario/bajo-minimo")
    public ResponseEntity<Map<String, Object>> inventarioBajoMinimo(
            @RequestParam BigDecimal stockActual,
            @RequestParam BigDecimal stockMinimo) {

        Map<String, Object> inferencia = motorReglas.evaluarInventario(stockActual, stockMinimo);
        return ResponseEntity.ok(inferencia);
    }

    /**
     * Evaluacion encadenada: estado de OP, avances e inventario.
     * Combina varias reglas mediante forward chaining.
     *
     * @param estadoOp         estado de la OP
     * @param contadorAvances  contador de avances de la OP
     * @param stockActual      stock actual del inventario
     * @param stockMinimo      stock minimo del inventario
     * @return hechos inferidos por todas las reglas aplicables
     */
    @GetMapping("/escenario-completo")
    public ResponseEntity<Map<String, Object>> escenarioCompleto(
            @RequestParam String estadoOp,
            @RequestParam(defaultValue = "0") Integer contadorAvances,
            @RequestParam BigDecimal stockActual,
            @RequestParam BigDecimal stockMinimo) {

        Map<String, Object> inferencia = motorReglas.evaluarEscenarioCompleto(
                estadoOp, contadorAvances, stockActual, stockMinimo);
        return ResponseEntity.ok(inferencia);
    }
}