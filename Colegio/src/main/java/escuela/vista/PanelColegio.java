package escuela.vista;

import escuela.modelo.Colegio;
import escuela.modelo.Gestion;
import escuela.modelo.Gestion.Opcion;
import escuela.modelo.Colegio.Persona;
import escuela.modelo.Colegio.Horario;
import java.awt.*;
import java.sql.SQLException;
import java.text.ParseException;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

class PanelColegio extends JTabbedPane {
    private final Colegio colegio;
    private final Gestion gestion = new Gestion();
    private final JComboBox<Opcion> clase = new JComboBox<>();
    private final PanelGestion academica = new PanelGestion(gestion);
    private final JComboBox<Persona> alumnoAsistencia = new JComboBox<>();
    private final JComboBox<Persona> alumnoNotas = new JComboBox<>();
    private final JComboBox<Persona> maestroHorario = new JComboBox<>();
    private final Tabla asistencias = new Tabla("Fecha", "Estado");
    private final Tabla notas = new Tabla("Materia", "Nota");
    private final Tabla horarios = new Tabla("Materia", "Período / grado / sección / jornada", "Día", "Inicio", "Fin");
    private final Tabla resumen = new Tabla("Código", "Estudiante", "Presencias", "Ausencias", "Promedio");
    private final Tabla maestrosGrupo = new Tabla("Maestro", "Materia");
    private final String[] dias = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
    private final JComboBox<String> dia = new JComboBox<>(dias);
    private final JTextField inicio = new JTextField("07:00"), fin = new JTextField("08:00");
    private List<Horario> turnos = List.of();

    PanelColegio(Colegio colegio) {
        this.colegio = colegio;
        addTab("Estudiantes", new Personas(false));
        addTab("Maestros", new Personas(true));
        addTab("Horarios", panelHorarios());
        addTab("Asistencia", panelAsistencia());
        addTab("Notas", panelNotas());
        addTab("Reporte", panelReporte());
        addTab("Gestión", academica);
        addChangeListener(e -> actualizarDetalle());
    }

    // Los dos formularios comparten los mismos campos, salvo la materia del maestro.
    private class Personas extends JPanel {
        final boolean maestro;
        final JTextField codigo = new JTextField(), nombre = new JTextField(),
                carrera = new JTextField(), materia = new JTextField();
        final JSpinner grado = numero(1, 12);
        final Tabla tabla;
        final JButton guardar = new JButton("Registrar");

        Personas(boolean maestro) {
            super(new BorderLayout());
            this.maestro = maestro;
            tabla = maestro ? new Tabla("Código", "Nombre", "Grado", "Carrera", "Materia")
                    : new Tabla("Código", "Nombre", "Grado", "Carrera");
            JPanel campos = campos();
            campo(campos, "Código", codigo);
            campo(campos, "Nombre completo", nombre);
            campo(campos, "Grado", grado);
            campo(campos, "Carrera", carrera);
            if (maestro) campo(campos, "Materia", materia);
            add(cabecera(campos, guardar, boton("Nuevo", this::nuevo)), BorderLayout.NORTH);
            add(new JScrollPane(tabla), BorderLayout.CENTER);
            tabla.getSelectionModel().addListSelectionListener(e -> {
                int fila = tabla.getSelectedRow();
                if (e.getValueIsAdjusting()) return;
                if (fila < 0) {
                    if (!codigo.isEditable()) nuevo();
                    return;
                }
                codigo.setText(tabla.getValueAt(fila, 0).toString());
                nombre.setText(tabla.getValueAt(fila, 1).toString());
                grado.setValue(tabla.getValueAt(fila, 2));
                carrera.setText(tabla.getValueAt(fila, 3).toString());
                if (maestro) materia.setText(tabla.getValueAt(fila, 4).toString());
                codigo.setEditable(false);
                guardar.setText("Guardar cambios");
            });
            guardar.addActionListener(e -> ejecutar(this::guardar));
            ejecutar(this::cargar);
        }

        void cargar() throws SQLException {
            List<Persona> filas = colegio.personas(maestro);
            tabla.vaciar();
            for (Persona p : filas) tabla.modelo.addRow(new Object[]{p.codigo(), p.nombre(), p.grado(), p.carrera(), p.materia()});
            if (maestro) opciones(maestroHorario, filas);
            else {
                opciones(alumnoAsistencia, filas);
                opciones(alumnoNotas, filas);
            }
        }

        void nuevo() {
            tabla.clearSelection();
            codigo.setEditable(true);
            codigo.setText("");
            nombre.setText("");
            grado.setValue(1);
            carrera.setText("");
            materia.setText("");
            guardar.setText("Registrar");
            codigo.requestFocusInWindow();
        }

        void guardar() throws SQLException {
            String c = texto(codigo, "Código", 15), n = texto(nombre, "Nombre", 80);
            String grupo = texto(carrera, "Carrera", 50);
            String asignatura = maestro ? texto(materia, "Materia", 50) : null;
            int g = valor(grado);
            if (tabla.getSelectedRow() >= 0) colegio.editarPersona(new Persona(c, n, g, grupo, asignatura), maestro);
            else if (maestro) colegio.registrarMaestro(c, n, g, grupo, asignatura);
            else {
                var opciones = gestion.opciones(Gestion.ENCARGADOS);
                if (opciones.isEmpty()) throw new IllegalArgumentException("Primero registra al encargado en Gestión → Familias.");
                JComboBox<Opcion> encargado = new JComboBox<>(opciones.toArray(Opcion[]::new));
                JTextField parentesco = new JTextField(15);
                JPanel datos = new JPanel(new GridLayout(0, 1));
                datos.add(new JLabel("Encargado principal")); datos.add(encargado);
                datos.add(new JLabel("Parentesco")); datos.add(parentesco);
                if (JOptionPane.showConfirmDialog(this, datos, "Familia del alumno",
                        JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
                gestion.registrarAlumno(c, n, g, grupo, ((Opcion)encargado.getSelectedItem()).id(),
                        texto(parentesco, "Parentesco", 50));
            }
            nuevo();
            resumen.vaciar();
            maestrosGrupo.vaciar();
            cargar();
        }
    }

    private JPanel panelHorarios() {
        JPanel campos = campos();
        JPanel tiempos = campos();
        campo(campos, "Maestro", maestroHorario);
        campo(campos, "Materia y sección", clase);
        campo(tiempos, "Día", dia);
        campo(tiempos, "Inicio (HH:mm)", inicio);
        campo(tiempos, "Fin (HH:mm)", fin);
        JButton guardar = new JButton("Agregar horario");
        horarios.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int fila = horarios.getSelectedRow();
            if (fila < 0) {
                dia.setSelectedIndex(0);
                inicio.setText("07:00");
                fin.setText("08:00");
                guardar.setText("Agregar horario");
            } else {
                Horario h = turnos.get(fila);
                clase.setSelectedIndex(-1);
                for (int i = 0; i < clase.getItemCount(); i++)
                    if (clase.getItemAt(i).id().equals(String.valueOf(h.asignacion()))) clase.setSelectedIndex(i);
                dia.setSelectedIndex(h.dia() - 1);
                inicio.setText(h.inicio().toString());
                fin.setText(h.fin().toString());
                guardar.setText("Guardar cambios");
            }
        });
        guardar.addActionListener(e -> ejecutar(() -> {
            Persona maestro = elegido(maestroHorario, "maestro");
            int fila = horarios.getSelectedRow();
            int id = fila < 0 ? 0 : turnos.get(fila).id();
            Opcion asignada = (Opcion)clase.getSelectedItem();
            if (asignada == null) throw new IllegalArgumentException("Selecciona una clase. Puedes asignarla en Gestión → Docencia.");
            colegio.guardarHorario(maestro.codigo(), new Horario(id, dia.getSelectedIndex() + 1,
                    hora(inicio), hora(fin), Integer.parseInt(asignada.id()), null, null));
            cargarHorarios();
        }));
        maestroHorario.addActionListener(e -> actualizarDetalle());
        JButton nuevo = boton("Nuevo", () -> {
            horarios.clearSelection();
            dia.setSelectedIndex(0);
            inicio.setText("07:00");
            fin.setText("08:00");
        });
        JPanel datosClase = new JPanel(new GridLayout(2, 1, 0, 5));
        datosClase.add(campos);
        datosClase.add(tiempos);
        horarios.getColumnModel().getColumn(1).setPreferredWidth(280);
        return panel(datosClase, new JScrollPane(horarios), guardar, nuevo);
    }

    private void cargarHorarios() throws SQLException {
        horarios.vaciar();
        Persona p = (Persona) maestroHorario.getSelectedItem();
        clase.removeAllItems();
        if (p == null) return;
        for (Opcion o : gestion.opciones("""
                SELECT a.id,CONCAT(t.nombre,' / ',g.etiqueta) FROM Asignacion a JOIN Asignatura t ON t.id=a.materia
                JOIN %s g ON g.id=a.seccion WHERE a.maestro=? ORDER BY t.nombre,g.etiqueta
                """.formatted(Gestion.GRUPOS_CON_NOMBRE), p.codigo())) clase.addItem(o);
        turnos = colegio.horarios(p.codigo());
        for (Horario h : turnos) horarios.modelo.addRow(new Object[]{h.materia(),h.grupo(),dias[h.dia() - 1], h.inicio(), h.fin()});
    }

    private JPanel panelAsistencia() {
        JPanel campos = campos();
        JTextField fecha = new JTextField(LocalDate.now().toString());
        JComboBox<String> estado = new JComboBox<>(new String[]{"Presente", "Ausente"});
        campo(campos, "Estudiante", alumnoAsistencia);
        campo(campos, "Fecha (AAAA-MM-DD)", fecha);
        campo(campos, "Estado", estado);
        alumnoAsistencia.addActionListener(e -> actualizarDetalle());
        return panel(campos, new JScrollPane(asistencias), boton("Guardar asistencia", () -> {
            Persona p = elegido(alumnoAsistencia, "estudiante");
            LocalDate diaClase;
            try { diaClase = LocalDate.parse(fecha.getText().trim()); }
            catch (DateTimeParseException error) { throw new IllegalArgumentException("Usa una fecha válida en formato AAAA-MM-DD."); }
            colegio.marcarAsistencia(p.codigo(), diaClase, estado.getSelectedIndex() == 0);
            actualizarDetalle();
        }));
    }

    private JPanel panelNotas() {
        JPanel campos = campos();
        JTextField materia = new JTextField();
        JSpinner nota = numero(0, 100);
        campo(campos, "Estudiante", alumnoNotas);
        campo(campos, "Materia", materia);
        campo(campos, "Nota sobre 100", nota);
        alumnoNotas.addActionListener(e -> actualizarDetalle());
        return panel(campos, new JScrollPane(notas), boton("Guardar nota", () -> {
            Persona p = elegido(alumnoNotas, "estudiante");
            colegio.registrarNota(p.codigo(), texto(materia, "Materia", 50), valor(nota));
            materia.setText("");
            actualizarDetalle();
        }));
    }

    private void actualizarDetalle() {
        ejecutar(() -> {
            switch (getSelectedIndex()) {
                case 6 -> academica.refrescar();
                case 2 -> cargarHorarios();
                case 3 -> {
                    asistencias.vaciar();
                    Persona p = (Persona) alumnoAsistencia.getSelectedItem();
                    if (p != null) asistencias.llenar(colegio.tablaAsistencia(p.codigo()));
                }
                case 4 -> {
                    notas.vaciar();
                    Persona p = (Persona) alumnoNotas.getSelectedItem();
                    if (p != null) notas.llenar(colegio.tablaCalificaciones(p.codigo()));
                }
            }
        });
    }

    private JPanel panelReporte() {
        JPanel campos = campos();
        JSpinner grado = numero(1, 12);
        JTextField carrera = new JTextField();
        campo(campos, "Grado", grado);
        campo(campos, "Carrera", carrera);
        JPanel tablas = new JPanel(new GridLayout(2, 1, 0, 6));
        tablas.add(new JScrollPane(resumen));
        tablas.add(new JScrollPane(maestrosGrupo));
        return panel(campos, tablas, boton("Ver reporte", () -> {
            String grupo = texto(carrera, "Carrera", 50);
            int g = valor(grado);
            List<String[]> alumnos = colegio.tablaResumenGrupo(g, grupo);
            List<String[]> maestros = colegio.tablaMaestrosGrupo(g, grupo);
            resumen.llenar(alumnos);
            maestrosGrupo.llenar(maestros);
        }));
    }

    private static class Tabla extends JTable {
        final DefaultTableModel modelo;
        Tabla(String... columnas) {
            modelo = new DefaultTableModel(columnas, 0) {
                @Override public boolean isCellEditable(int fila, int columna) { return false; }
            };
            setModel(modelo);
            setRowHeight(24);
            setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            getTableHeader().setReorderingAllowed(false);
            setFillsViewportHeight(true);
        }
        void vaciar() { modelo.setRowCount(0); }
        void llenar(List<String[]> filas) {
            vaciar();
            for (String[] fila : filas) modelo.addRow(fila);
        }
    }

    private interface Accion { void ejecutar() throws SQLException; }

    private void ejecutar(Accion accion) {
        try { accion.ejecutar(); }
        catch (SQLException | IllegalArgumentException error) {
            String mensaje = error.getMessage();
            if (error instanceof SQLException sql) {
                if (sql.getErrorCode() == 2627 || sql.getErrorCode() == 2601)
                    mensaje = "Ese registro ya existe. Revisa el código, la fecha o la materia.";
                if (sql.getErrorCode() == 208 && mensaje.contains("Horario"))
                    mensaje = "Falta la tabla de horarios. Revisa la base Colegio y las instrucciones de instalación.";
            }
            JOptionPane.showMessageDialog(this, mensaje, "Colegio", JOptionPane.WARNING_MESSAGE);
        }
    }

    private JButton boton(String titulo, Accion accion) {
        JButton boton = new JButton(titulo);
        boton.addActionListener(e -> ejecutar(accion));
        return boton;
    }

    private static String texto(JTextField campo, String etiqueta, int limite) {
        String s = campo.getText().trim();
        if (s.isEmpty() || s.length() > limite) {
            campo.requestFocusInWindow();
            throw new IllegalArgumentException(etiqueta + " debe tener entre 1 y " + limite + " caracteres.");
        }
        return s;
    }

    private static LocalTime hora(JTextField campo) {
        String s = campo.getText().trim();
        if (s.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return LocalTime.parse(s);
        throw new IllegalArgumentException("Escribe la hora en formato de 24 horas, por ejemplo 07:30.");
    }

    private static JSpinner numero(int minimo, int maximo) {
        return new JSpinner(new SpinnerNumberModel(minimo, minimo, maximo, 1));
    }

    private static int valor(JSpinner numero) {
        try { numero.commitEdit(); }
        catch (ParseException error) { throw new IllegalArgumentException("Revisa el valor numérico."); }
        return (int) numero.getValue();
    }

    private static void opciones(JComboBox<Persona> combo, List<Persona> filas) {
        Persona anterior = (Persona) combo.getSelectedItem();
        combo.setModel(new DefaultComboBoxModel<>(filas.toArray(Persona[]::new)));
        if (anterior != null)
            for (Persona p : filas) if (p.codigo().equals(anterior.codigo())) combo.setSelectedItem(p);
    }

    private static Persona elegido(JComboBox<Persona> combo, String tipo) {
        Persona p = (Persona) combo.getSelectedItem();
        if (p == null) throw new IllegalArgumentException("Selecciona un " + tipo + ".");
        return p;
    }

    private static JPanel campos() { return new JPanel(new GridLayout(1, 0, 8, 0)); }

    private static void campo(JPanel campos, String titulo, JComponent entrada) {
        JPanel par = new JPanel(new BorderLayout(0, 3));
        par.add(new JLabel(titulo), BorderLayout.NORTH);
        par.add(entrada, BorderLayout.CENTER);
        campos.add(par);
    }

    private static JPanel cabecera(JPanel campos, JButton... botones) {
        JPanel arriba = new JPanel(new BorderLayout());
        arriba.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        arriba.add(campos, BorderLayout.NORTH);
        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 6));
        for (JButton boton : botones) acciones.add(boton);
        arriba.add(acciones, BorderLayout.SOUTH);
        return arriba;
    }

    private static JPanel panel(JPanel campos, Component centro, JButton... botones) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(cabecera(campos, botones), BorderLayout.NORTH);
        panel.add(centro, BorderLayout.CENTER);
        return panel;
    }
}
