package escuela;

import escuela.controlador.ControlEscolar;
import escuela.modelo.Colegio;
import escuela.modelo.ConexionDB;
import escuela.vista.Consola;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        if (!java.awt.GraphicsEnvironment.isHeadless()
                && !(args.length > 0 && args[0].equals("--consola"))) {
            javax.swing.SwingUtilities.invokeLater(() -> new escuela.vista.VentanaColegio().setVisible(true));
            return;
        }
        try (Scanner entrada = new Scanner(System.in)) {
            Consola vista = new Consola(entrada);
            new ControlEscolar(vista, new Colegio()).iniciar(vista);
        } catch (NoSuchElementException fin) {
            System.out.println("Entrada finalizada.");
        } finally {
            try { ConexionDB.cerrarConexion(); }
            catch (SQLException error) { System.out.println(error.getMessage()); }
        }
    }
}
