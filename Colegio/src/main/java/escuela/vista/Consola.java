package escuela.vista;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Scanner;

public class Consola implements VistaEscolar {
    private final Scanner entrada;
    public Consola(Scanner entrada) { this.entrada = entrada; }

    public int menu() {
        System.out.println("""
                
                COLEGIO
                1. Registrar estudiante
                2. Controlar asistencia
                3. Calificaciones
                4. Ver reporte por grado y carrera
                5. Registrar maestro
                0. Salir""");
        return numero("Opción", 0, 5);
    }

    public String texto(String campo, int limite) {
        while (true) {
            System.out.print(campo + ": ");
            String valor = entrada.nextLine().trim();
            if (!valor.isEmpty() && valor.length() <= limite) return valor;
            System.out.println("Escriba entre 1 y " + limite + " caracteres.");
        }
    }

    public int numero(String campo, int minimo, int maximo) {
        while (true) {
            try {
                int valor = Integer.parseInt(texto(campo, 10));
                if (valor >= minimo && valor <= maximo) return valor;
            } catch (NumberFormatException error) {
                // Se vuelve a solicitar el número.
            }
            System.out.println("Ingrese un entero entre " + minimo + " y " + maximo + ".");
        }
    }

    public LocalDate fecha() {
        while (true) {
            System.out.print("Fecha (AAAA-MM-DD, Enter para hoy): ");
            String valor = entrada.nextLine().trim();
            if (valor.isEmpty()) return LocalDate.now();
            try { return LocalDate.parse(valor); }
            catch (DateTimeParseException error) { System.out.println("Fecha inválida."); }
        }
    }

    public void mostrar(String mensaje) { System.out.println(mensaje); }

    public void listado(String encabezado, List<String> filas) {
        mostrar(encabezado);
        if (filas.isEmpty()) mostrar("(Sin registros)");
        for (String fila : filas) mostrar(fila);
    }
}
