package pe.hrg.construmet.logica.reglas;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Reglas concretas del dominio de producciÃ³n expresadas en estilo de programaciÃ³n lÃ³gica.
 *
 * <p>Cada regla es un conocimiento declarativo: si se cumplen ciertas condiciones sobre
 * los hechos, se infiere una conclusiÃ³n (nuevo hecho) que el sistema puede consultar.</p>
 */
public class ReglasProduccion {

    // ------------------------------------------------------------------
    // Regla: Una OP puede iniciarse si estÃ¡ PROGRAMADA y no tiene avances
    // ------------------------------------------------------------------
    public static final Regla OP_PUEDE_INICIARSE = new Regla() {
        @Override
        public String getId() {
            return "OP_PUEDE_INICIARSE";
        }

        @Override
        public boolean condicion(Map<String, Object> hechos) {
            String estado = (String) hechos.get("estado.op");
            Integer avances = (Integer) hechos.get("avances.contador");
            return "PROGRAMADA".equals(estado) && (avances == null || avances == 0);
        }

        @Override
        public void accion(Map<String, Object> hechos) {
            hechos.put("puede.iniciar.op", true);
            hechos.put("recomendacion", "La OP estÃ¡ lista para iniciar producciÃ³n.");
        }
    };

    // ------------------------------------------------------------------
    // Regla: Una OP no puede iniciarse si ya tiene avances registrados
    // ------------------------------------------------------------------
    public static final Regla OP_YA_TIENE_AVANCES = new Regla() {
        @Override
        public String getId() {
            return "OP_YA_TIENE_AVANCES";
        }

        @Override
        public boolean condicion(Map<String, Object> hechos) {
            Integer avances = (Integer) hechos.get("avances.contador");
            return avances != null && avances > 0;
        }

        @Override
        public void accion(Map<String, Object> hechos) {
            hechos.put("puede.iniciar.op", false);
            hechos.put("recomendacion", "La OP ya tiene avances registrados; no se puede iniciar de nuevo.");
        }
    };

    // ------------------------------------------------------------------
    // Regla: Un lote estÃ¡ completado si su avance >= cantidad programada
    // ------------------------------------------------------------------
    public static final Regla LOTE_COMPLETADO = new Regla() {
        @Override
        public String getId() {
            return "LOTE_COMPLETADO";
        }

        @Override
        public boolean condicion(Map<String, Object> hechos) {
            BigDecimal cantidad = (BigDecimal) hechos.get("lote.cantidad_programada");
            BigDecimal avanzado = (BigDecimal) hechos.get("lote.cantidad_avanzada");
            return cantidad != null && avanzado != null && avanzado.compareTo(cantidad) >= 0;
        }

        @Override
        public void accion(Map<String, Object> hechos) {
            hechos.put("lote.estado", "COMPLETADO");
            hechos.put("lote.puede_dividirse", false);
        }
    };

    // ------------------------------------------------------------------
    // Regla: Un pedido estÃ¡ atendido si no tiene lÃ­neas pendientes
    // ------------------------------------------------------------------
    public static final Regla PEDIDO_COMPLETADO = new Regla() {
        @Override
        public String getId() {
            return "PEDIDO_COMPLETADO";
        }

        @Override
        public boolean condicion(Map<String, Object> hechos) {
            Boolean lineasPendientes = (Boolean) hechos.get("pedido.tiene_lineas_pendientes");
            return lineasPendientes != null && !lineasPendientes;
        }

        @Override
        public void accion(Map<String, Object> hechos) {
            hechos.put("pedido.estado_inferido", "COMPLETADA");
            hechos.put("pedido.puede_despacharse", false);
        }
    };

    // ------------------------------------------------------------------
    // Regla: Alerta de inventario por debajo del mÃ­nimo
    // ------------------------------------------------------------------
    public static final Regla INVENTARIO_BAJO_MINIMO = new Regla() {
        @Override
        public String getId() {
            return "INVENTARIO_BAJO_MINIMO";
        }

        @Override
        public boolean condicion(Map<String, Object> hechos) {
            BigDecimal stock = (BigDecimal) hechos.get("inventario.stock_actual");
            BigDecimal minimo = (BigDecimal) hechos.get("inventario.stock_minimo");
            return stock != null && minimo != null && stock.compareTo(minimo) < 0;
        }

        @Override
        public void accion(Map<String, Object> hechos) {
            hechos.put("inventario.requiere_compra", true);
            hechos.put("alerta.inventario", "Stock por debajo del minimo; considerar orden de compra.");
        }
    };

    // ------------------------------------------------------------------
    // Regla encadenada: si puede iniciar OP y hay stock bajo, priorizar producciÃ³n
    // ------------------------------------------------------------------
    public static final Regla PRIORIZAR_PRODUCCION = new Regla() {
        @Override
        public String getId() {
            return "PRIORIZAR_PRODUCCION";
        }

        @Override
        public boolean condicion(Map<String, Object> hechos) {
            Boolean puedeIniciar = (Boolean) hechos.get("puede.iniciar.op");
            Boolean requiereCompra = (Boolean) hechos.get("inventario.requiere_compra");
            return Boolean.TRUE.equals(puedeIniciar) && Boolean.TRUE.equals(requiereCompra);
        }

        @Override
        public void accion(Map<String, Object> hechos) {
            hechos.put("prioridad.sugerida", "PRODUCIR_PRIMERO");
            hechos.put("recomendacion", "Se sugiere iniciar la OP antes de generar compra de materiales.");
        }
    };
}