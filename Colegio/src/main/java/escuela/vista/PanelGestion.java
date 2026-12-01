package escuela.vista;

import escuela.modelo.Gestion;
import escuela.modelo.Gestion.Opcion;
import java.awt.*;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import static escuela.modelo.Gestion.*;

// Un formulario con tabla para cada tarea. Los campos de relación muestran nombres.
class PanelGestion extends JPanel {
    private final Gestion db;
    private final JComboBox<String> area = new JComboBox<>(new String[]{"Organización","Familias","Docencia","Matrículas","Consultas"});
    private final JComboBox<String> tarea = new JComboBox<>();
    private final JPanel formulario = new JPanel(), acciones = new JPanel(new FlowLayout(FlowLayout.LEFT));
    private final JTable tabla = new JTable();
    private final JLabel estado = new JLabel(" ");
    private final List<Campo> campos = new ArrayList<>();
    private boolean cambiando;
    private String tablaSQL, consulta;
    private String[] encabezados;
    private List<String[]> datos = List.of();
    private final JButton guardar = new JButton("Registrar");
    private static final String SECCIONES_CON_CUPO = """
        SELECT g.id,CONCAT(g.etiqueta,' (',g.cupo-COUNT(m.id),' libres, ',p.estado,')')
        FROM %s g JOIN Periodo p ON p.id=g.periodo LEFT JOIN Matricula m ON m.seccion=g.id AND m.activa=1
        GROUP BY g.id,g.etiqueta,g.cupo,p.estado ORDER BY g.etiqueta
        """.formatted(Gestion.GRUPOS_CON_NOMBRE);
    private static final String[][] TAREAS = {
        {"Grados","Jornadas","Períodos","Secciones y cupos"},
        {"Padres y encargados","Vínculos por alumno"},
        {"Asignaturas","Especialidades","Especialidades del maestro","Asignaciones docentes"},
        {"Gestionar matrículas"},
        {"Matriculados por grupo","Directorio familiar","Clases por docente","Disponibilidad de cupos","Historial por alumno"}
    };

    PanelGestion(Gestion db) {
        super(new BorderLayout(6,6));
        this.db=db;
        setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
        JPanel arriba=new JPanel(new BorderLayout());
        JPanel selector=new JPanel(new FlowLayout(FlowLayout.LEFT));
        selector.add(new JLabel("Área")); selector.add(area);
        selector.add(new JLabel("Tarea")); selector.add(tarea);
        arriba.add(selector,BorderLayout.NORTH);
        arriba.add(formulario,BorderLayout.CENTER);
        arriba.add(acciones,BorderLayout.SOUTH);
        add(arriba,BorderLayout.NORTH);
        tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabla.getTableHeader().setReorderingAllowed(false);
        tabla.setRowHeight(24);
        add(new JScrollPane(tabla),BorderLayout.CENTER);
        add(estado,BorderLayout.SOUTH);
        guardar.addActionListener(e -> intentar(this::guardar));
        tabla.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !cambiando) seleccionar();
        });
        area.addActionListener(e -> { tareas(); refrescar(); });
        tarea.addActionListener(e -> { if (!cambiando) refrescar(); });
        tareas();
    }

    private void tareas() {
        cambiando=true;
        tarea.setModel(new DefaultComboBoxModel<>(TAREAS[area.getSelectedIndex()]));
        cambiando=false;
    }

    void refrescar() { intentar(this::abrir); }
    private String tarea() { return (String)tarea.getSelectedItem(); }
    private boolean reporte() { return area.getSelectedIndex()==4; }
    private boolean matriculas() { return area.getSelectedIndex()==3; }

    private void abrir() throws SQLException {
        formulario.removeAll(); acciones.removeAll(); campos.clear(); consulta=null; tablaSQL=null;
        estado.setText(" "); datos=List.of();
        tabla.setModel(modelo(new String[0]));
        formulario.setLayout(new GridLayout(0,3,8,4));
        if (reporte()) configurarReporte(); else configurarEdicion();
        if (reporte()) {
            accion("Consultar",this::cargar);
        } else {
            if (matriculas()) {
                accion("Matricular",()->matricular("Matricular"));
                accion("Corregir",()->matricular("Corregir"));
                accion("Cancelar matrícula",()->matricular("Cancelar"));
            } else acciones.add(guardar);
            accion("Nuevo",this::limpiar);
        }
        if (!reporte()) accion("Actualizar tabla",this::abrir);
        revalidate(); repaint();
        limpiar(); cargar();
    }

    private void configurarEdicion() throws SQLException {
        switch(tarea()) {
            case "Grados" -> { tablaSQL="Grado"; texto("nombre","Nombre",60); }
            case "Jornadas" -> { tablaSQL="Jornada"; texto("nombre","Nombre",60); }
            case "Períodos" -> {
                tablaSQL="Periodo"; texto("nombre","Período",60); lista("estado","Estado","Abierto","Cerrado");
            }
            case "Secciones y cupos" -> {
                tablaSQL="Seccion"; opciones("periodo","Período",PERIODOS); opciones("grado","Grado",GRADOS);
                texto("nombre","Sección",60); opciones("jornada","Jornada",JORNADAS);
                entero("cupo","Cupo"); opciones("responsable","Maestro responsable",DOCENTES);
            }
            case "Padres y encargados" -> {
                tablaSQL="Encargado"; texto("nombre","Nombre completo",80); texto("telefono","Teléfono",30);
                texto("emergencia","Contacto de emergencia (teléfono)",80);
            }
            case "Vínculos por alumno" -> {
                tablaSQL="Vinculo"; opciones("alumno","Alumno",ALUMNOS); opciones("encargado","Padre o encargado",ENCARGADOS);
                texto("parentesco","Parentesco",50);
                agregar(new Campo("principal","Encargado principal",List.of(new Opcion("1","Sí"),new Opcion("0","No"))));
            }
            case "Asignaturas" -> { tablaSQL="Asignatura"; texto("nombre","Materia",60); }
            case "Especialidades" -> { tablaSQL="Especialidad"; texto("nombre","Especialidad",60); }
            case "Especialidades del maestro" -> {
                tablaSQL="DocenteEspecialidad"; opciones("maestro","Docente",DOCENTES);
                opciones("especialidad","Especialidad","SELECT id,nombre FROM Especialidad ORDER BY nombre");
            }
            case "Asignaciones docentes" -> {
                tablaSQL="Asignacion"; opciones("maestro","Docente",DOCENTES); opciones("materia","Materia",MATERIAS);
                opciones("seccion","Sección",GRUPOS);
            }
            case "Gestionar matrículas" -> {
                tablaSQL="Matricula"; opciones("alumno","Alumno",ALUMNOS); opciones("seccion","Sección y cupos",SECCIONES_CON_CUPO);
                lista("tipo","Tipo de ingreso","Nuevo","Reingreso"); texto("motivo","Motivo de corrección o cancelación",200);
                consulta="""
                    SELECT m.id,m.alumno,m.seccion,m.tipo,
                        (SELECT TOP 1 h.motivo FROM Historial h WHERE h.matricula=m.id ORDER BY h.id DESC),
                        CASE WHEN m.activa=1 THEN 'Activa' ELSE 'Cancelada' END
                    FROM Matricula m ORDER BY m.id DESC
                    """;
                encabezados=new String[]{"N.º","Alumno","Grupo","Ingreso","Motivo del cambio","Estado"};
            }
        }
        if (consulta==null) {
            String columnas=String.join(",",campos.stream().map(c->c.columna).toList());
            if ("Vinculo".equals(tablaSQL)) columnas="alumno,encargado,parentesco,CONVERT(int,principal)";
            consulta="SELECT id,"+columnas+" FROM "+tablaSQL+" ORDER BY id";
            List<String> titulos=new ArrayList<>(List.of("N.º"));
            for(Campo c:campos) titulos.add(c.titulo);
            encabezados=titulos.toArray(String[]::new);
        }
    }

    private void configurarReporte() throws SQLException {
        switch(tarea()) {
            case "Matriculados por grupo" -> {
                opciones("periodo","Período",PERIODOS); opciones("grado","Grado",GRADOS); opciones("seccion","Sección",GRUPOS);
                consulta="""
                    SELECT p.nombre,g.nombre,s.nombre,j.nombre,e.codigo,e.nombre,m.tipo
                    FROM Matricula m JOIN Estudiante e ON e.codigo=m.alumno JOIN Seccion s ON s.id=m.seccion
                    JOIN Periodo p ON p.id=m.periodo JOIN Grado g ON g.id=s.grado JOIN Jornada j ON j.id=s.jornada
                    WHERE m.activa=1 AND (? IS NULL OR p.id=?) AND (? IS NULL OR g.id=?) AND (? IS NULL OR s.id=?) ORDER BY p.nombre,g.id,s.nombre,e.nombre
                    """;
                encabezados=new String[]{"Período","Grado","Sección","Jornada","Código","Alumno","Ingreso"};
            }
            case "Directorio familiar" -> {
                opciones("alumno","Alumno",ALUMNOS);
                consulta="""
                    SELECT e.codigo,e.nombre,f.nombre,v.parentesco,f.telefono,f.emergencia,CASE WHEN v.principal=1 THEN N'Sí' ELSE N'No' END
                    FROM Vinculo v JOIN Encargado f ON f.id=v.encargado JOIN Estudiante e ON e.codigo=v.alumno
                    WHERE (? IS NULL OR e.codigo=?) ORDER BY e.nombre,v.principal DESC
                    """;
                encabezados=new String[]{"Código","Alumno","Encargado","Parentesco","Teléfono","Emergencia","Principal"};
            }
            case "Clases por docente" -> {
                opciones("maestro","Docente",DOCENTES);
                consulta="""
                    SELECT m.codigo,m.nombre,t.nombre,g.etiqueta FROM Asignacion a JOIN Maestro m ON m.codigo=a.maestro
                    JOIN Asignatura t ON t.id=a.materia JOIN %s g ON g.id=a.seccion
                    WHERE (? IS NULL OR m.codigo=?) ORDER BY m.nombre,g.etiqueta,t.nombre
                    """.formatted(Gestion.GRUPOS_CON_NOMBRE);
                encabezados=new String[]{"Código","Docente","Asignatura","Período / grado / sección / jornada"};
            }
            case "Disponibilidad de cupos" -> {
                opciones("periodo","Período",PERIODOS);
                consulta="""
                    SELECT g.etiqueta,d.nombre,p.estado,g.cupo,COUNT(m.id),g.cupo-COUNT(m.id)
                    FROM %s g JOIN Periodo p ON p.id=g.periodo JOIN Maestro d ON d.codigo=g.responsable
                    LEFT JOIN Matricula m ON m.seccion=g.id AND m.activa=1 WHERE (? IS NULL OR p.id=?)
                    GROUP BY g.etiqueta,d.nombre,p.estado,g.cupo ORDER BY g.etiqueta
                    """.formatted(Gestion.GRUPOS_CON_NOMBRE);
                encabezados=new String[]{"Grupo","Responsable","Período","Cupo","Matriculados","Libres"};
            }
            case "Historial por alumno" -> {
                opciones("alumno","Alumno",ALUMNOS);
                consulta="""
                    SELECT e.codigo,e.nombre,m.id,CONVERT(varchar(19),h.fecha,120),h.accion,h.grupo,h.tipo,h.motivo
                    FROM Historial h JOIN Matricula m ON m.id=h.matricula JOIN Estudiante e ON e.codigo=m.alumno
                    WHERE (? IS NULL OR e.codigo=?) ORDER BY h.id DESC
                    """;
                encabezados=new String[]{"Código","Alumno","Matrícula","Fecha","Movimiento","Grupo en esa fecha","Ingreso","Motivo"};
            }
        }
    }

    private void cargar() throws SQLException {
        List<Object> parametros=new ArrayList<>();
        if(reporte()) for(Campo c:campos) {
            Object filtro=c.valor(false);
            parametros.add(filtro); parametros.add(filtro);
        }
        datos=db.filas(consulta,parametros.toArray());
        DefaultTableModel m=modelo(encabezados);
        for(String[] fila:datos) {
            String[] visible=fila.clone();
            if(!reporte()) for(int i=0;i<campos.size();i++) visible[i+1]=campos.get(i).etiqueta(fila[i+1]);
            m.addRow(visible);
        }
        tabla.setModel(m);
        estado.setText("Grado".equals(tablaSQL) ? "Selecciona uno de los 12 grados para cambiar su nombre." : datos.size()+" registros");
        if ("Grado".equals(tablaSQL)) guardar.setEnabled(tabla.getSelectedRow()>=0);
    }

    private static DefaultTableModel modelo(String[] columnas) {
        return new DefaultTableModel(columnas,0) {
            @Override public boolean isCellEditable(int f,int c) { return false; }
        };
    }

    private void seleccionar() {
        int fila=tabla.getSelectedRow();
        if(reporte() || fila>=datos.size()) return;
        if(fila<0) {
            for(Campo c:campos) c.entrada.setEnabled(true);
            guardar.setText("Registrar");
            return;
        }
        for(int i=0;i<campos.size();i++) campos.get(i).poner(datos.get(fila)[i+1]);
        if(matriculas()) campos.get(3).poner(null);
        guardar.setText("Guardar cambios");
        guardar.setEnabled(true);
        if(matriculas() || "Vinculo".equals(tablaSQL)) campos.get(0).entrada.setEnabled(false);
        if("Vinculo".equals(tablaSQL)) campos.get(1).entrada.setEnabled(false);
    }

    private void limpiar() {
        tabla.clearSelection();
        for(Campo c:campos) { c.entrada.setEnabled(true); c.poner(null); }
        guardar.setText("Registrar");
        guardar.setEnabled(!"Grado".equals(tablaSQL));
    }

    private void guardar() throws SQLException {
        int fila=tabla.getSelectedRow();
        List<String> valores=new ArrayList<>();
        for(Campo c:campos) valores.add(c.valor(true));
        if("Vinculo".equals(tablaSQL)) db.guardarVinculo(
                valores.get(0), valores.get(1), valores.get(2), "1".equals(valores.get(3)));
        else if(fila<0) {
            if("Grado".equals(tablaSQL)) throw new IllegalArgumentException("Los grados 1 a 12 ya están creados. Selecciona el que deseas modificar.");
            String nombres=String.join(",",campos.stream().map(c->c.columna).toList());
            String marcas=String.join(",",java.util.Collections.nCopies(valores.size(),"?"));
            db.ejecutar("INSERT INTO "+tablaSQL+" ("+nombres+") VALUES ("+marcas+")",valores.toArray());
        } else {
            String id = datos.get(fila)[0];
            if ("Seccion".equals(tablaSQL)) {
                db.editarSeccion(id, valores.get(0), valores.get(1), valores.get(2), valores.get(3),
                        Integer.parseInt(valores.get(4)), valores.get(5));
            } else if ("Asignacion".equals(tablaSQL)) {
                db.editarAsignacion(id, valores.get(0), valores.get(1), valores.get(2));
            } else {
                actualizarRegistro(id, valores);
            }
        }
        limpiar(); cargar();
    }

    private void actualizarRegistro(String id, List<String> valores) throws SQLException {
            String cambios=String.join(",",campos.stream().map(c->c.columna+"=?").toList());
            valores.add(id);
            db.ejecutar("UPDATE "+tablaSQL+" SET "+cambios+" WHERE id=?",valores.toArray());
    }

    private void matricular(String accion) throws SQLException {
        int fila=tabla.getSelectedRow();
        if(accion.equals("Matricular") && fila>=0) throw new IllegalArgumentException("Pulsa Nuevo antes de matricular.");
        if(!accion.equals("Matricular") && fila<0) throw new IllegalArgumentException("Selecciona la matrícula que deseas cambiar.");
        String alumno=campos.get(0).valor(true), seccion=campos.get(1).valor(true);
        String tipo=campos.get(2).valor(true), motivo=campos.get(3).valor(!accion.equals("Matricular"));
        if(accion.equals("Cancelar") && JOptionPane.showConfirmDialog(this,"¿Cancelar la matrícula seleccionada?",
                "Confirmar cancelación",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION) return;
        int id = fila < 0 ? 0 : Integer.parseInt(datos.get(fila)[0]);
        if ("Cancelar".equals(accion)) db.cancelarMatricula(id, alumno, motivo);
        else db.guardarMatricula(id, alumno, seccion, tipo, motivo);
        abrir();
    }

    private void texto(String col,String titulo,int limite) { agregar(new Campo(col,titulo,limite,false)); }
    private void entero(String col,String titulo) { agregar(new Campo(col,titulo,10,true)); }
    private void opciones(String col,String titulo,String sql) throws SQLException {
        List<Opcion> filas=db.opciones(sql);
        if(reporte()) filas.add(0,new Opcion(null,"Todos"));
        agregar(new Campo(col,titulo,filas));
    }
    private void lista(String col,String titulo,String... valores) {
        agregar(new Campo(col,titulo,Arrays.stream(valores).map(v->new Opcion(v,v)).toList()));
    }
    private void agregar(Campo c) {
        campos.add(c);
        JPanel panel=new JPanel(new BorderLayout());
        panel.add(new JLabel(c.titulo),BorderLayout.NORTH); panel.add(c.entrada,BorderLayout.CENTER);
        formulario.add(panel);
    }

    private static class Campo {
        final String columna,titulo;
        final JComponent entrada;
        JComboBox<Opcion> opciones;
        JTextField texto;
        int limite;
        boolean entero;
        Campo(String col,String titulo,int limite,boolean entero) {
            this.columna=col; this.titulo=titulo; this.limite=limite; this.entero=entero;
            texto=new JTextField(); entrada=texto;
        }
        Campo(String col,String titulo,List<Opcion> filas) {
            this.columna=col; this.titulo=titulo;
            opciones=new JComboBox<>(filas.toArray(Opcion[]::new)); entrada=opciones;
        }
        String etiqueta(String id) {
            if(opciones!=null) for(int i=0;i<opciones.getItemCount();i++) {
                Opcion o=opciones.getItemAt(i); if(java.util.Objects.equals(o.id(),id)) return o.nombre();
            }
            return id;
        }
        void poner(String valor) {
            if(texto!=null) texto.setText(valor==null?"":valor);
            else {
                opciones.setSelectedIndex(opciones.getItemCount()==0?-1:0);
                if(valor!=null) for(int i=0;i<opciones.getItemCount();i++)
                    if(valor.equals(opciones.getItemAt(i).id())) opciones.setSelectedIndex(i);
            }
        }
        String valor(boolean requerido) {
            Opcion o=opciones==null?null:(Opcion)opciones.getSelectedItem();
            String v=texto==null?(o==null?null:o.id()):texto.getText().trim();
            if(requerido && (v==null || v.isEmpty())) throw new IllegalArgumentException("Completa el campo "+titulo+".");
            if(texto!=null && v.length()>limite) throw new IllegalArgumentException(titulo+" admite hasta "+limite+" caracteres.");
            if(entero) try {
                if(Integer.parseInt(v)<1) throw new NumberFormatException();
            } catch(NumberFormatException e) { throw new IllegalArgumentException(titulo+" debe ser un entero positivo."); }
            return v;
        }
    }
    private interface Accion { void hacer() throws SQLException; }
    private void accion(String titulo,Accion accion) {
        JButton b=new JButton(titulo); acciones.add(b); b.addActionListener(e->intentar(accion));
    }
    private void intentar(Accion accion) {
        try { accion.hacer(); }
        catch(SQLException | IllegalArgumentException e) {
            String mensaje=e.getMessage();
            if(e instanceof SQLException sql && (sql.getErrorCode()==2627 || sql.getErrorCode()==2601))
                mensaje="Ya existe un registro con esos datos.";
            if(e instanceof SQLException sql && sql.getErrorCode()==208) mensaje="Falta una tabla de Gestión. Revisa la base Colegio y las instrucciones de instalación.";
            JOptionPane.showMessageDialog(this,mensaje,"Gestión escolar",JOptionPane.WARNING_MESSAGE);
        }
    }
}
