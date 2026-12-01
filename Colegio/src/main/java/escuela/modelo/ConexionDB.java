package escuela.modelo;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class ConexionDB {
    private static final String URL = "jdbc:sqlserver://localhost:1433;"
            + "databaseName=Colegio;"
            + "encrypt=true;"
            + "trustServerCertificate=true;";
    private static final String USER = "sa";
    private static final String PASSWORD = "martinez2004"; // Escriba aquí su contraseña local.

    private static Connection conexion = null;

    public static Connection getConexion() throws SQLException {
        if (conexion == null || conexion.isClosed()) {
            if (PASSWORD.isEmpty()) {
                throw new SQLException("Escriba su contraseña en PASSWORD dentro de ConexionDB.java.");
            }
            try {
                Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
            } catch (ClassNotFoundException e) {
                throw new SQLException("No se encontró el driver JDBC de SQL Server.", e);
            }
            DriverManager.setLoginTimeout(6);
            conexion = DriverManager.getConnection(URL, USER, PASSWORD);
            System.out.println("Conexión exitosa con SQL Server.");
        }
        return conexion;
    }

    public static void cerrarConexion() throws SQLException {
        if (conexion != null && !conexion.isClosed()) {
            conexion.close();
            System.out.println("Conexión con SQL Server cerrada.");
        }
        conexion = null;
    }
}
