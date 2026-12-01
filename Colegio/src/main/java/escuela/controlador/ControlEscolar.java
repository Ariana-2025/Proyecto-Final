package escuela.controlador;

import escuela.modelo.Colegio;
import escuela.vista.Consola;
import escuela.vista.VistaEscolar;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class ControlEscolar {
    private final VistaEscolar vista;
    private final Colegio colegio;

    public ControlEscolar(VistaEscolar vista, Colegio colegio) {
        this.vista = vista;
        this.colegio = colegio;
    }

    public void iniciar(Consola consola) {
        int opcion;
        do {
            opcion = consola.menu();
            try {
                switch (opcion) {
                    case 1 -> registrarEstudiante();
                    case 2 -> asistencia();
                    case 3 -> calificaciones();
                    case 4 -> reporte();
                    case 5 -> registrarMaestro();
                    case 0 -> vista.mostrar("Hasta luego.");
                }
            } catch (SQLException error) {
                if (error.getErrorCode() == 2627 || error.getErrorCode() == 2601) {
                    vista.mostrar("El registro ya existe. Revise el código, la fecha o la materia.");
                } else {
                    vista.mostrar("No se completó la operación. " + error.getMessage());
                }
            }
        } while (opcion != 0);
    }

    private int grado() { return vista.numero("Grado (1 a 12)", 1, 12); }
    private String carrera() { return vista.texto("Carrera (ej. Primaria o Informática)", 50); }

    private void registrarEstudiante() throws SQLException {
        String codigo = vista.texto("Código del estudiante", 15);
        String nombre = vista.texto("Nombre completo", 80);
        escuela.modelo.Gestion gestion = new escuela.modelo.Gestion();
        var responsables = gestion.opciones(escuela.modelo.Gestion.ENCARGADOS);
        if (responsables.isEmpty()) {
            vista.mostrar("Registra el encargado en la pestaña Familias del JFrame.");
            return;
        }
        for (var responsable : responsables) vista.mostrar(responsable.id() + " - " + responsable.nombre());
        String id = vista.texto("Número del encargado principal", 10);
        String parentesco = vista.texto("Parentesco", 50);
        gestion.registrarAlumno(codigo, nombre, grado(), carrera(), id, parentesco);
        vista.mostrar("Estudiante registrado.");
    }

    private void registrarMaestro() throws SQLException {
        String codigo = vista.texto("Código del maestro", 15);
        String nombre = vista.texto("Nombre completo", 80);
        colegio.registrarMaestro(codigo, nombre, grado(), carrera(), vista.texto("Materia", 50));
        vista.mostrar("Maestro registrado.");
    }

    private String elegirEstudiante() throws SQLException {
        List<String> estudiantes = colegio.estudiantes();
        vista.listado("Código | Estudiante | Grado | Carrera", estudiantes);
        if (estudiantes.isEmpty()) return null;
        String codigo = vista.texto("Código del estudiante", 15);
        if (colegio.existeEstudiante(codigo)) return codigo;
        vista.mostrar("No se encontró ese código.");
        return null;
    }

    public void asistencia() throws SQLException {
        String codigo = elegirEstudiante();
        if (codigo == null) return;
        LocalDate fecha = vista.fecha();
        int estado = vista.numero("1. Presente   2. Ausente", 1, 2);
        colegio.marcarAsistencia(codigo, fecha, estado == 1);
        vista.mostrar("Asistencia guardada.");
    }

    public void calificaciones() throws SQLException {
        int opcion = vista.numero("1. Ver notas   2. Registrar nota   0. Volver", 0, 2);
        if (opcion == 0) return;
        String codigo = elegirEstudiante();
        if (codigo == null) return;
        if (opcion == 1) {
            vista.listado("Materia | Nota sobre 100", colegio.calificaciones(codigo));
        } else {
            String materia = vista.texto("Materia", 50);
            int nota = vista.numero("Nota final", 0, 100);
            colegio.registrarNota(codigo, materia, nota);
            vista.mostrar("Nota guardada.");
        }
    }

    public void reporte() throws SQLException {
        int grado = grado();
        String carrera = carrera();
        vista.mostrar("Reporte de grado " + grado + " - " + carrera);
        vista.listado("Código | Estudiante | Presencias | Ausencias | Promedio",
                colegio.resumenGrupo(grado, carrera));
        vista.listado("Maestro | Materia", colegio.maestrosGrupo(grado, carrera));
    }
}
