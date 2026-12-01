package escuela.vista;

import java.time.LocalDate;
import java.util.List;

public interface VistaEscolar {
    String texto(String campo, int limite);
    int numero(String campo, int minimo, int maximo);
    LocalDate fecha();
    void mostrar(String mensaje);
    void listado(String encabezado, List<String> filas);
}
