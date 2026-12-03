package pe.hrg.construmet.logica.reglas;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Motor de inferencia simple por encadenamiento hacia adelante (forward chaining).
 *
 * <p>Repite la evaluaciÃ³n de todas las reglas registradas hasta que no surjan
 * nuevos hechos (punto fijo). Cada regla se dispara una sola vez por ciclo de
 * hechos nuevos para evitar bucles infinitos.</p>
 */
public class MotorReglas {

    private final Map<String, Object> hechos = new HashMap<>();
    private final List<Regla> reglas = new ArrayList<>();
    private final Set<String> reglasDisparadas = new HashSet<>();

    /**
     * Agrega o actualiza un hecho en la base de conocimientos.
     */
    public void agregarHecho(String nombre, Object valor) {
        Objects.requireNonNull(nombre, "El nombre del hecho no puede ser nulo");
        hechos.put(nombre, valor);
    }

    /**
     * Obtiene el valor de un hecho por su nombre.
     */
    public Object getHecho(String nombre) {
        return hechos.get(nombre);
    }

    /**
     * Registra una nueva regla en el motor.
     */
    public void agregarRegla(Regla regla) {
        Objects.requireNonNull(regla, "La regla no puede ser nula");
        reglas.add(regla);
    }

    /**
     * Devuelve una copia inmodificable de las reglas registradas.
     */
    public List<Regla> getReglas() {
        return Collections.unmodifiableList(new ArrayList<>(reglas));
    }

    /**
     * Ejecuta el motor hasta llegar a un punto fijo (no se agregan mÃ¡s hechos).
     *
     * <p>En cada iteraciÃ³n se evalÃºan todas las reglas. Cuando una regla se dispara
     * y aÃąade un hecho nuevo, se marca como disparada y se vuelve a evaluar todo
     * hasta que no queden cambios.</p>
     */
    public void ejecutar() {
        boolean cambio = true;
        while (cambio) {
            cambio = false;
            int hechosPrevios = hechos.size();
            for (Regla regla : reglas) {
                if (regla.seDispara(hechos) && !reglasDisparadas.contains(regla.getId())) {
                    regla.accion(hechos);
                    reglasDisparadas.add(regla.getId());
                }
            }
            cambio = hechos.size() != hechosPrevios;
        }
    }

    /**
     * Devuelve una copia inmodificable del estado actual de los hechos.
     */
    public Map<String, Object> obtenerEstado() {
        return Collections.unmodifiableMap(new HashMap<>(hechos));
    }

    /**
     * Limpia los hechos y las marcas de disparo, pero conserva las reglas registradas.
     * Esto permite reutilizar el motor con nuevos hechos sin volver a registrar reglas.
     */
    public void reiniciar() {
        hechos.clear();
        reglasDisparadas.clear();
    }

    /**
     * Limpia completamente el motor: hechos, reglas y marcas de disparo.
     */
    public void limpiarTodo() {
        hechos.clear();
        reglas.clear();
        reglasDisparadas.clear();
    }
}