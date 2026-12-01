package escuela.modelo;

import java.sql.*;
import java.util.*;

// Las consultas y los campos provienen de los formularios del programa.
// Los valores ingresados por el usuario siempre viajan como parámetros.
public class Gestion {
    public record Opcion(String id, String nombre) {
        @Override public String toString() { return nombre; }
    }

    public static final String ALUMNOS = "SELECT codigo,CONCAT(codigo,' - ',nombre) FROM Estudiante ORDER BY nombre";
    public static final String DOCENTES = "SELECT codigo,CONCAT(codigo,' - ',nombre) FROM Maestro ORDER BY nombre";
    public static final String ENCARGADOS = "SELECT id,CONCAT(nombre,' (',telefono,', #',id,')') FROM Encargado ORDER BY nombre";
    // Construye el nombre que aparece en los combos y reportes.
    public static final String GRUPOS_CON_NOMBRE = """
            (SELECT s.id,s.periodo,s.cupo,s.responsable,
                    CONCAT(p.nombre,' / ',g.nombre,' / ',s.nombre,' / ',j.nombre) AS etiqueta
             FROM Seccion s JOIN Periodo p ON p.id=s.periodo
             JOIN Grado g ON g.id=s.grado JOIN Jornada j ON j.id=s.jornada)
            """;
    public static final String GRUPOS = "SELECT id,etiqueta FROM " + GRUPOS_CON_NOMBRE + " grupo ORDER BY etiqueta";
    public static final String MATERIAS = "SELECT id,nombre FROM Asignatura ORDER BY nombre";
    public static final String GRADOS = "SELECT id,nombre FROM Grado ORDER BY id";
    public static final String PERIODOS = "SELECT id,nombre FROM Periodo ORDER BY nombre";
    public static final String JORNADAS = "SELECT id,nombre FROM Jornada ORDER BY nombre";

    private PreparedStatement preparar(String sql, Object... valores) throws SQLException {
        PreparedStatement p = ConexionDB.getConexion().prepareStatement(sql);
        try {
            for (int i=0; i<valores.length; i++) p.setObject(i+1,valores[i]);
            return p;
        } catch (SQLException e) { p.close(); throw e; }
    }

    public List<String[]> filas(String sql, Object... valores) throws SQLException {
        List<String[]> filas = new ArrayList<>();
        try (PreparedStatement p=preparar(sql,valores); ResultSet r=p.executeQuery()) {
            int columnas=r.getMetaData().getColumnCount();
            while (r.next()) {
                String[] fila=new String[columnas];
                for (int i=0;i<columnas;i++) fila[i]=r.getString(i+1);
                filas.add(fila);
            }
        }
        return filas;
    }

    public List<Opcion> opciones(String sql, Object... valores) throws SQLException {
        List<Opcion> lista=new ArrayList<>();
        for(String[] fila:filas(sql,valores)) lista.add(new Opcion(fila[0],fila[1]));
        return lista;
    }

    public void ejecutar(String sql,Object... valores) throws SQLException {
        try (PreparedStatement p=preparar(sql,valores)) { p.execute(); }
    }

    // Si falla un paso, se deshacen también los cambios anteriores.
    // SERIALIZABLE protege el último cupo cuando dos personas matriculan a la vez.
    private interface Operacion { void realizar() throws SQLException; }

    private void enTransaccion(Operacion operacion) throws SQLException {
        Connection con = ConexionDB.getConexion();
        int aislamiento = con.getTransactionIsolation();
        con.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
        try {
            con.setAutoCommit(false);
            try {
                operacion.realizar();
                con.commit();
            } catch (SQLException | RuntimeException error) {
                con.rollback();
                throw error;
            } finally {
                con.setAutoCommit(true);
            }
        } finally {
            con.setTransactionIsolation(aislamiento);
        }
    }

    public void registrarAlumno(String codigo, String nombre, int grado, String carrera,
                                String encargado, String parentesco) throws SQLException {
        enTransaccion(() -> {
            ejecutar("INSERT INTO Estudiante(codigo,nombre,grado,carrera) VALUES(?,?,?,?)",
                    codigo, nombre, grado, carrera);
            ejecutar("INSERT INTO Vinculo(alumno,encargado,parentesco,principal) VALUES(?,?,?,1)",
                    codigo, encargado, parentesco);
        });
    }

    private boolean existe(String sql, Object... valores) throws SQLException {
        return !filas(sql, valores).isEmpty();
    }

    public void guardarVinculo(String alumno, String encargado, String parentesco, boolean principal) throws SQLException {
        enTransaccion(() -> {
            if (principal) {
                ejecutar("UPDATE Vinculo SET principal=0 WHERE alumno=? AND encargado<>? AND principal=1",
                        alumno, encargado);
            } else if (!existe("SELECT id FROM Vinculo WHERE alumno=? AND encargado<>? AND principal=1", alumno, encargado)) {
                throw new SQLException("Selecciona primero un encargado principal.");
            }

            if (existe("SELECT id FROM Vinculo WHERE alumno=? AND encargado=?", alumno, encargado)) {
                ejecutar("UPDATE Vinculo SET parentesco=?,principal=? WHERE alumno=? AND encargado=?",
                        parentesco, principal, alumno, encargado);
            } else {
                ejecutar("INSERT INTO Vinculo(alumno,encargado,parentesco,principal) VALUES(?,?,?,?)",
                        alumno, encargado, parentesco, principal);
            }
        });
    }

    private String[] matriculaActiva(int id, String alumno, String motivo) throws SQLException {
        if (motivo == null || motivo.isBlank()) throw new SQLException("Escribe el motivo del cambio.");
        List<String[]> resultado = filas("SELECT periodo,seccion,tipo FROM Matricula WHERE id=? AND alumno=? AND activa=1", id, alumno);
        if (resultado.isEmpty()) throw new SQLException("Selecciona una matrícula activa del alumno.");
        return resultado.get(0);
    }

    // Se guarda una copia del nombre del grupo tal como estaba el día del movimiento.
    private void anotarHistorial(int id, String seccion, String tipo, String accion, String motivo) throws SQLException {
        ejecutar("INSERT INTO Historial(matricula,grupo,tipo,accion,motivo) "
                + "SELECT ?,g.etiqueta,?,?,? FROM " + GRUPOS_CON_NOMBRE + " g WHERE g.id=?",
                id, tipo, accion, motivo, seccion);
    }

    public void cancelarMatricula(int id, String alumno, String motivo) throws SQLException {
        enTransaccion(() -> {
            String[] anterior = matriculaActiva(id, alumno, motivo);
            ejecutar("UPDATE Matricula SET activa=0 WHERE id=?", id);
            anotarHistorial(id, anterior[1], anterior[2], "Cancelar", motivo);
        });
    }

    // id = 0 para una matrícula nueva. Un id existente indica una corrección.
    public void guardarMatricula(int id, String alumno, String seccion, String tipo, String motivo) throws SQLException {
        enTransaccion(() -> {
            List<String[]> grupos = filas("SELECT s.periodo,s.cupo,p.estado FROM Seccion s "
                    + "JOIN Periodo p ON p.id=s.periodo WHERE s.id=?", seccion);
            if (grupos.isEmpty()) throw new SQLException("Selecciona una sección.");
            String[] grupo = grupos.get(0);
            String periodo = grupo[0];
            int cupo = Integer.parseInt(grupo[1]);
            if (!"Abierto".equalsIgnoreCase(grupo[2])) throw new SQLException("El período está cerrado.");
            if (id != 0) {
                String[] anterior = matriculaActiva(id, alumno, motivo);
                if (!periodo.equals(anterior[0])) throw new SQLException("La corrección debe ser del mismo período.");
            }
            if (!existe("SELECT id FROM Vinculo WHERE alumno=? AND principal=1", alumno))
                throw new SQLException("Asigna un encargado principal antes de matricular.");
            if (existe("SELECT id FROM Matricula WHERE alumno=? AND periodo=? AND activa=1 AND id<>?", alumno, periodo, id))
                throw new SQLException("El alumno ya tiene una matrícula activa en ese período.");
            String ocupados = filas("SELECT COUNT(*) FROM Matricula WHERE seccion=? AND activa=1 AND id<>?", seccion, id).get(0)[0];
            if (Integer.parseInt(ocupados) >= cupo) throw new SQLException("La sección ya está llena.");

            if (id == 0) {
                ejecutar("INSERT INTO Matricula(alumno,periodo,seccion,tipo,activa) VALUES(?,?,?,?,1)",
                        alumno, periodo, seccion, tipo);
                String nuevoId = filas("SELECT id FROM Matricula WHERE alumno=? AND periodo=? AND activa=1", alumno, periodo).get(0)[0];
                anotarHistorial(Integer.parseInt(nuevoId), seccion, tipo, "Matricular", motivo);
            } else {
                ejecutar("UPDATE Matricula SET seccion=?,tipo=? WHERE id=?", seccion, tipo, id);
                anotarHistorial(id, seccion, tipo, "Corregir", motivo);
            }
        });
    }

    public void editarSeccion(String id, String periodo, String grado, String nombre, String jornada,
                              int cupo, String responsable) throws SQLException {
        enTransaccion(() -> {
            String ocupados = filas("SELECT COUNT(*) FROM Matricula WHERE seccion=? AND activa=1", id).get(0)[0];
            if (cupo < Integer.parseInt(ocupados)) throw new SQLException("El cupo es menor al número de matriculados.");
            boolean cambiaGrupo = existe("SELECT id FROM Seccion WHERE id=? AND (periodo<>? OR grado<>? OR jornada<>?)",
                    id, periodo, grado, jornada);
            if (cambiaGrupo && (existe("SELECT id FROM Matricula WHERE seccion=?", id) || existe("SELECT id FROM Asignacion WHERE seccion=?", id)))
                throw new SQLException("La sección tiene matrículas o clases. Crea otra para cambiar de grupo.");
            ejecutar("UPDATE Seccion SET periodo=?,grado=?,nombre=?,jornada=?,cupo=?,responsable=? WHERE id=?",
                    periodo, grado, nombre, jornada, cupo, responsable, id);
        });
    }

    public void editarAsignacion(String id, String maestro, String materia, String seccion) throws SQLException {
        enTransaccion(() -> {
            boolean cambiaClase = existe("SELECT id FROM Asignacion WHERE id=? AND (maestro<>? OR materia<>? OR seccion<>?)",
                    id, maestro, materia, seccion);
            if (cambiaClase && existe("SELECT id FROM Horario WHERE asignacion=?", id))
                throw new SQLException("La clase ya tiene horarios. Registra otra asignación.");
            ejecutar("UPDATE Asignacion SET maestro=?,materia=?,seccion=? WHERE id=?", maestro, materia, seccion, id);
        });
    }
}
