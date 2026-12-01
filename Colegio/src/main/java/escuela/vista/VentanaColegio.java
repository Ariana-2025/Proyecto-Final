package escuela.vista;

import escuela.modelo.Colegio;
import escuela.modelo.ConexionDB;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.SQLException;
import javax.swing.*;

public class VentanaColegio extends JFrame {
    public VentanaColegio() {
        super("Colegio");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        add(new PanelColegio(new Colegio()));
        setSize(920, 520);
        setMinimumSize(new java.awt.Dimension(650, 420));
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent evento) {
                try { ConexionDB.cerrarConexion(); }
                catch (SQLException error) { JOptionPane.showMessageDialog(VentanaColegio.this, error.getMessage()); }
            }
        });
    }
}
