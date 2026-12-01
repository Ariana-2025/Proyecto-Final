-- Instalación nueva. Ejecutar una vez para crear la base completa.
CREATE DATABASE Colegio;
GO
USE Colegio;
GO

CREATE TABLE Estudiante (
    codigo NVARCHAR(15) PRIMARY KEY,
    nombre NVARCHAR(80) NOT NULL,
    grado INT NOT NULL CHECK (grado BETWEEN 1 AND 12),
    carrera NVARCHAR(50) NOT NULL
);

CREATE TABLE Maestro (
    codigo NVARCHAR(15) PRIMARY KEY,
    nombre NVARCHAR(80) NOT NULL,
    grado INT NOT NULL CHECK (grado BETWEEN 1 AND 12),
    carrera NVARCHAR(50) NOT NULL,
    materia NVARCHAR(50) NOT NULL
);

-- Una marca de asistencia por estudiante y día.
CREATE TABLE Asistencia (
    estudiante NVARCHAR(15) NOT NULL REFERENCES Estudiante(codigo),
    fecha DATE NOT NULL,
    presente BIT NOT NULL,
    PRIMARY KEY (estudiante, fecha)
);

-- Una nota final por estudiante y materia.
CREATE TABLE Calificacion (
    estudiante NVARCHAR(15) NOT NULL REFERENCES Estudiante(codigo),
    materia NVARCHAR(50) NOT NULL,
    nota INT NOT NULL CHECK (nota BETWEEN 0 AND 100),
    PRIMARY KEY (estudiante, materia)
);


-- Organización del colegio

CREATE TABLE Grado (
    id INT PRIMARY KEY CHECK (id BETWEEN 1 AND 12),
    nombre NVARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE Jornada (
    id INT IDENTITY PRIMARY KEY,
    nombre NVARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE Periodo (
    id INT IDENTITY PRIMARY KEY,
    nombre NVARCHAR(60) NOT NULL UNIQUE,
    estado VARCHAR(10) NOT NULL CHECK (estado IN ('Abierto', 'Cerrado'))
);

CREATE TABLE Seccion (
    id INT IDENTITY PRIMARY KEY,
    periodo INT NOT NULL REFERENCES Periodo(id),
    grado INT NOT NULL REFERENCES Grado(id),
    nombre NVARCHAR(60) NOT NULL,
    jornada INT NOT NULL REFERENCES Jornada(id),
    cupo INT NOT NULL CHECK (cupo > 0),
    responsable NVARCHAR(15) NOT NULL REFERENCES Maestro(codigo),
    UNIQUE (periodo, grado, jornada, nombre),
    UNIQUE (id, periodo)
);

-- Materias, maestros y horarios

CREATE TABLE Asignatura (
    id INT IDENTITY PRIMARY KEY,
    nombre NVARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE Especialidad (
    id INT IDENTITY PRIMARY KEY,
    nombre NVARCHAR(60) NOT NULL UNIQUE
);

CREATE TABLE DocenteEspecialidad (
    id INT IDENTITY PRIMARY KEY,
    maestro NVARCHAR(15) NOT NULL REFERENCES Maestro(codigo),
    especialidad INT NOT NULL REFERENCES Especialidad(id),
    UNIQUE (maestro, especialidad)
);

CREATE TABLE Asignacion (
    id INT IDENTITY PRIMARY KEY,
    maestro NVARCHAR(15) NOT NULL REFERENCES Maestro(codigo),
    materia INT NOT NULL REFERENCES Asignatura(id),
    seccion INT NOT NULL REFERENCES Seccion(id),
    UNIQUE (maestro, materia, seccion),
    UNIQUE (id, maestro)
);

-- La asignación indica qué materia imparte el maestro y en qué sección.
CREATE TABLE Horario (
    id INT IDENTITY PRIMARY KEY,
    maestro NVARCHAR(15) NOT NULL REFERENCES Maestro(codigo),
    asignacion INT NULL,
    dia INT NOT NULL CHECK (dia BETWEEN 1 AND 7),
    inicio TIME(0) NOT NULL,
    fin TIME(0) NOT NULL,
    CHECK (inicio < fin),
    CONSTRAINT FK_Horario_Asignacion FOREIGN KEY (asignacion, maestro)
        REFERENCES Asignacion(id, maestro)
);

-- Padres y encargados

CREATE TABLE Encargado (
    id INT IDENTITY PRIMARY KEY,
    nombre NVARCHAR(80) NOT NULL,
    telefono NVARCHAR(30) NOT NULL,
    emergencia NVARCHAR(80) NOT NULL
);

CREATE TABLE Vinculo (
    id INT IDENTITY PRIMARY KEY,
    alumno NVARCHAR(15) NOT NULL REFERENCES Estudiante(codigo),
    encargado INT NOT NULL REFERENCES Encargado(id),
    parentesco NVARCHAR(50) NOT NULL,
    principal BIT NOT NULL,
    UNIQUE (alumno, encargado)
);

-- El valor 1 indica que es el encargado principal del alumno.
CREATE UNIQUE INDEX un_principal ON Vinculo(alumno) WHERE principal = 1;

-- Matrículas e historial

CREATE TABLE Matricula (
    id INT IDENTITY PRIMARY KEY,
    alumno NVARCHAR(15) NOT NULL REFERENCES Estudiante(codigo),
    periodo INT NOT NULL REFERENCES Periodo(id),
    seccion INT NOT NULL,
    tipo VARCHAR(12) NOT NULL CHECK (tipo IN ('Nuevo', 'Reingreso')),
    activa BIT NOT NULL,
    FOREIGN KEY (seccion, periodo) REFERENCES Seccion(id, periodo)
);

-- Solo se permite una matrícula activa por alumno y período.
CREATE UNIQUE INDEX una_activa ON Matricula(alumno, periodo) WHERE activa = 1;
CREATE INDEX ocupacion ON Matricula(seccion, activa);

CREATE TABLE Historial (
    id INT IDENTITY PRIMARY KEY,
    matricula INT NOT NULL REFERENCES Matricula(id),
    fecha DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
    accion NVARCHAR(20) NOT NULL,
    grupo NVARCHAR(350) NOT NULL,
    tipo VARCHAR(12) NOT NULL,
    motivo NVARCHAR(200) NULL
);

INSERT INTO Grado (id, nombre) VALUES
    (1, N'Grado 1'),
    (2, N'Grado 2'),
    (3, N'Grado 3'),
    (4, N'Grado 4'),
    (5, N'Grado 5'),
    (6, N'Grado 6'),
    (7, N'Grado 7'),
    (8, N'Grado 8'),
    (9, N'Grado 9'),
    (10, N'Grado 10'),
    (11, N'Grado 11'),
    (12, N'Grado 12');

-- Ejemplos ficticios para probar el menú.
INSERT INTO Estudiante VALUES ('E01', N'Luna Prado', 10, N'Informática');
INSERT INTO Maestro VALUES ('M01', N'Elena Pino', 10, N'Informática', N'Matemáticas');
INSERT INTO Asistencia VALUES ('E01', '20261120', 1);
INSERT INTO Calificacion VALUES ('E01', N'Matemáticas', 85);

INSERT INTO Asignatura (nombre) VALUES (N'Matemáticas');
