package escuela.modelo;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class Colegio {
    private PreparedStatement preparar(String sql, Object... datos) throws SQLException {
        PreparedStatement consulta = ConexionDB.getConexion().prepareStatement(sql);
        try {
            for (int i = 0; i < datos.length; i++) {
                consulta.setObject(i + 1, datos[i]);
            }
            return consulta;
        } catch (SQLException error) {
            consulta.close();
            throw error;
        }
    }

    private void guardar(String sql, Object... datos) throws SQLException {
        try (PreparedStatement consulta = preparar(sql, datos)) {
            consulta.executeUpdate();
        }
    }

    private List<String[]> leerTabla(String sql, Object... datos) throws SQLException {
        List<String[]> filas = new ArrayList<>();
        try (PreparedStatement consulta = preparar(sql, datos);
             ResultSet resultado = consulta.executeQuery()) {
            int columnas = resultado.getMetaData().getColumnCount();
            while (resultado.next()) {
                String[] valores = new String[columnas];
                for (int i = 1; i <= columnas; i++) {
                    String valor = resultado.getString(i);
                    valores[i - 1] = valor == null ? "—" : valor;
                }
                filas.add(valores);
            }
        }
        return filas;
    }

    private List<String> leerFilas(String sql, Object... datos) throws SQLException {
        return comoTexto(leerTabla(sql, datos));
    }

    private List<String> comoTexto(List<String[]> tabla) {
        List<String> filas = new ArrayList<>();
        for (String[] fila : tabla) filas.add(String.join(" | ", fila));
        return filas;
    }

    public List<String[]> tablaAsistencia(String codigo) throws SQLException {
        return leerTabla("SELECT fecha, CASE WHEN presente=1 THEN 'Presente' ELSE 'Ausente' END "
                + "FROM Asistencia WHERE estudiante=? ORDER BY fecha DESC", codigo);
    }

    public void registrarMaestro(String codigo, String nombre, int grado, String carrera, String materia) throws SQLException {
        if (!leerFilas("SELECT codigo FROM Maestro WHERE codigo=?", codigo).isEmpty())
            throw new SQLException("Ya existe un registro de maestro con ese código.");
        guardar("INSERT INTO Maestro (codigo,nombre,grado,carrera,materia) VALUES (?,?,?,?,?)",
                codigo, nombre, grado, carrera, materia);
    }

    public void marcarAsistencia(String codigo, LocalDate fecha, boolean presente) throws SQLException {
        guardar("INSERT INTO Asistencia (estudiante,fecha,presente) VALUES (?,?,?)",
                codigo, Date.valueOf(fecha), presente);
    }

    public void registrarNota(String codigo, String materia, int nota) throws SQLException {
        guardar("INSERT INTO Calificacion (estudiante,materia,nota) VALUES (?,?,?)", codigo, materia, nota);
    }

    public List<String> calificaciones(String codigo) throws SQLException {
        return comoTexto(tablaCalificaciones(codigo));
    }

    public List<String[]> tablaCalificaciones(String codigo) throws SQLException {
        return leerTabla("SELECT materia,nota FROM Calificacion WHERE estudiante=? ORDER BY materia", codigo);
    }

    public boolean existeEstudiante(String codigo) throws SQLException {
        return !leerFilas("SELECT codigo FROM Estudiante WHERE codigo=?", codigo).isEmpty();
    }

    public List<String> estudiantes() throws SQLException {
        return leerFilas("SELECT codigo,nombre,grado,carrera FROM Estudiante ORDER BY grado,carrera,nombre");
    }

    public List<String> resumenGrupo(int grado, String carrera) throws SQLException {
        return comoTexto(tablaResumenGrupo(grado, carrera));
    }

    public List<String[]> tablaResumenGrupo(int grado, String carrera) throws SQLException {
        return leerTabla("""
            SELECT e.codigo, e.nombre,
                (SELECT COUNT(*) FROM Asistencia a WHERE a.estudiante=e.codigo AND a.presente=1),
                (SELECT COUNT(*) FROM Asistencia a WHERE a.estudiante=e.codigo AND a.presente=0),
                (SELECT CAST(AVG(c.nota * 1.0) AS DECIMAL(5,1))
                 FROM Calificacion c WHERE c.estudiante=e.codigo)
            FROM Estudiante e WHERE e.grado=? AND e.carrera=? ORDER BY e.nombre
            """, grado, carrera);
    }

    public List<String> maestrosGrupo(int grado, String carrera) throws SQLException {
        return comoTexto(tablaMaestrosGrupo(grado, carrera));
    }

    public List<String[]> tablaMaestrosGrupo(int grado, String carrera) throws SQLException {
        return leerTabla("SELECT nombre,materia FROM Maestro WHERE grado=? AND carrera=? ORDER BY nombre",
                grado, carrera);
    }

    public record Persona(String codigo, String nombre, int grado, String carrera, String materia) {
        @Override public String toString() { return codigo + " - " + nombre; }
    }

    public List<Persona> personas(boolean maestros) throws SQLException {
        String sql = maestros ? "SELECT codigo,nombre,grado,carrera,materia FROM Maestro ORDER BY nombre,codigo"
                : "SELECT codigo,nombre,grado,carrera,NULL FROM Estudiante ORDER BY nombre,codigo";
        List<Persona> personas = new ArrayList<>();
        try (PreparedStatement consulta = preparar(sql); ResultSet r = consulta.executeQuery()) {
            while (r.next()) personas.add(new Persona(r.getString(1), r.getString(2), r.getInt(3),
                    r.getString(4), r.getString(5)));
        }
        return personas;
    }

    public void editarPersona(Persona persona, boolean maestro) throws SQLException {
        String sql = maestro ? "UPDATE Maestro SET nombre=?,grado=?,carrera=?,materia=? WHERE codigo=?"
                : "UPDATE Estudiante SET nombre=?,grado=?,carrera=? WHERE codigo=?";
        Object[] datos = maestro
                ? new Object[]{persona.nombre(), persona.grado(), persona.carrera(), persona.materia(), persona.codigo()}
                : new Object[]{persona.nombre(), persona.grado(), persona.carrera(), persona.codigo()};
        try (PreparedStatement consulta = preparar(sql, datos)) {
            if (consulta.executeUpdate() == 0) throw new SQLException("Ya no existe ese registro.");
        }
    }

    public record Horario(int id, int dia, java.time.LocalTime inicio, java.time.LocalTime fin, int asignacion, String materia, String grupo) {
        @Override public String toString() {
            return java.time.DayOfWeek.of(dia).getDisplayName(java.time.format.TextStyle.FULL,
                    java.util.Locale.forLanguageTag("es")) + "  " + inicio + " - " + fin;
        }
    }

    public List<Horario> horarios(String maestro) throws SQLException {
        List<Horario> filas = new ArrayList<>();
        try (PreparedStatement consulta = preparar(
                """
                SELECT h.id,h.dia,h.inicio,h.fin,h.asignacion,COALESCE(t.nombre,m.materia),COALESCE(g.etiqueta,N'Pendiente')
                FROM Horario h JOIN Maestro m ON m.codigo=h.maestro
                LEFT JOIN Asignacion a ON a.id=h.asignacion LEFT JOIN Asignatura t ON t.id=a.materia
                LEFT JOIN %s g ON g.id=a.seccion WHERE h.maestro=? ORDER BY g.periodo,h.dia,h.inicio
                """.formatted(Gestion.GRUPOS_CON_NOMBRE), maestro);
             ResultSet r = consulta.executeQuery()) {
            while (r.next()) filas.add(new Horario(r.getInt(1), r.getInt(2),
                    r.getTime(3).toLocalTime(), r.getTime(4).toLocalTime(), r.getInt(5), r.getString(6), r.getString(7)));
        }
        return filas;
    }

    public void guardarHorario(String maestro, Horario h) throws SQLException {
        if (!h.inicio().isBefore(h.fin())) throw new SQLException("La hora final debe ser posterior al inicio.");
        Connection conexion = ConexionDB.getConexion();
        conexion.setAutoCommit(false);
        try {
            // Dos ventanas que guardan para el mismo maestro deben comprobar los turnos en orden.
            if (leerFilas("SELECT codigo FROM Maestro WITH (UPDLOCK,HOLDLOCK) WHERE codigo=?", maestro).isEmpty())
                throw new SQLException("El maestro ya no existe.");
            String inicio = h.inicio().toString();
            String fin = h.fin().toString();
            List<String[]> clase = leerTabla("""
                SELECT s.id,s.periodo FROM Asignacion a WITH(HOLDLOCK)
                JOIN Seccion s WITH(UPDLOCK,HOLDLOCK) ON s.id=a.seccion WHERE a.id=? AND a.maestro=?
                """, h.asignacion(), maestro);
            if (clase.isEmpty()) throw new SQLException("Selecciona una clase asignada a este maestro.");
            if (!leerFilas("""
                SELECT h.id FROM Horario h LEFT JOIN Asignacion a ON a.id=h.asignacion
                LEFT JOIN Seccion s ON s.id=a.seccion
                WHERE (h.maestro=? OR s.id=?) AND (s.periodo=? OR h.asignacion IS NULL)
                  AND h.dia=? AND h.id<>? AND h.inicio<? AND h.fin>?
                """, maestro, clase.get(0)[0], clase.get(0)[1], h.dia(), h.id(), fin, inicio).isEmpty())
                throw new SQLException("El maestro o la sección ya tiene clase a esa hora.");
            if (h.id() == 0) {
                guardar("INSERT INTO Horario (maestro,dia,inicio,fin,asignacion) VALUES (?,?,?,?,?)", maestro, h.dia(), inicio, fin, h.asignacion());
            } else {
                try (PreparedStatement consulta = preparar(
                        "UPDATE Horario SET dia=?,inicio=?,fin=?,asignacion=? WHERE id=? AND maestro=?",
                        h.dia(), inicio, fin, h.asignacion(), h.id(), maestro)) {
                    if (consulta.executeUpdate() == 0) throw new SQLException("El horario ya no existe.");
                }
            }
            conexion.commit();
        } catch (SQLException error) {
            conexion.rollback();
            throw error;
        } finally {
            conexion.setAutoCommit(true);
        }
    }
}
