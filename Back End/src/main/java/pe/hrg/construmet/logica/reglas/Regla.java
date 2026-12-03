package pe.hrg.construmet.logica.reglas;

import java.util.Map;
import java.util.Objects;

/**
 * Una regla de programación lógica: SI (condición sobre los hechos) ENTONCES (conclusión/acción).
 *
 * <p>Cada regla tiene un identificador único, una condiciÃ³n booleana que se evalÃºa sobre
 * el conjunto actual de hechos y una acciÃ³n que se ejecuta cuando la condiciÃ³n es cierta.</p>
 */
public interface Regla {

    String getId();

    /**
     * EvalÃºa si la regla se dispara sobre el conjunto actual de hechos.
     *
     * @param hechos mapa de nombre-&gt;valor de los hechos actuales
     * @return {@code true} si la condiciÃ³n de la regla se cumple
     */
    boolean condicion(Map<String, Object> hechos);

    /**
     * AciÃ³n ejecutada cuando la condiciÃ³n se cumple. Puede agregar o modificar hechos.
     *
     * @param hechos mapa mutable de hechos
     */
    void accion(Map<String, Object> hechos);

    default boolean seDispara(Map<String, Object> hechos) {
        Objects.requireNonNull(hechos, "El mapa de hechos no puede ser nulo");
        return condicion(hechos);
    }
}