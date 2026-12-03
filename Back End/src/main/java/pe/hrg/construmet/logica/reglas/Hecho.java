package pe.hrg.construmet.logica.reglas;

import java.util.Objects;

/**
 * Representa un hecho en la base de conocimientos del motor de programación lógica.
 *
 * <p>Ejemplo: {@code new Hecho("estado.op", "PROGRAMADA")}</p>
 */
public class Hecho {
    private final String nombre;
    private final Object valor;

    public Hecho(String nombre, Object valor) {
        this.nombre = Objects.requireNonNull(nombre, "El nombre del hecho no puede ser nulo");
        this.valor = valor;
    }

    public String getNombre() {
        return nombre;
    }

    public Object getValor() {
        return valor;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Hecho hecho = (Hecho) o;
        return Objects.equals(nombre, hecho.nombre) && Objects.equals(valor, hecho.valor);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nombre, valor);
    }

    @Override
    public String toString() {
        return nombre + "=" + valor;
    }
}