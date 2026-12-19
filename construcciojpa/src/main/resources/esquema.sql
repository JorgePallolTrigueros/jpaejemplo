-- Solo para bases nuevas. No modifica tablas existentes.
CREATE TABLE temas (
    id_tema INT AUTO_INCREMENT PRIMARY KEY,
    abreviatura VARCHAR(15), descripcion VARCHAR(80) NOT NULL
);
CREATE TABLE libros (
    isbn BIGINT PRIMARY KEY, titulo VARCHAR(140) NOT NULL, autor VARCHAR(120) NOT NULL,
    paginas INT NOT NULL, precio DECIMAL(10,2) NOT NULL, id_tema INT NOT NULL,
    FOREIGN KEY (id_tema) REFERENCES temas(id_tema),
    CHECK (precio >= 0 AND paginas > 0)
);
CREATE TABLE clientes (
    usuario VARCHAR(40) PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL, apellidos VARCHAR(120) NOT NULL,
    direccion VARCHAR(220) NOT NULL, fecha_alta DATE NOT NULL,
    password VARCHAR(255) NOT NULL, tipo_cliente VARCHAR(15) NOT NULL DEFAULT 'normal'
);
CREATE TABLE pedidos (
    id_pedido INT AUTO_INCREMENT PRIMARY KEY,
    domicilio_entrega VARCHAR(220) NOT NULL, estado VARCHAR(30) NOT NULL,
    fecha_alta DATE NOT NULL, usuario VARCHAR(40) NOT NULL,
    FOREIGN KEY (usuario) REFERENCES clientes(usuario)
);
CREATE TABLE lineas_pedido (
    id_lineas INT AUTO_INCREMENT PRIMARY KEY, cantidad INT NOT NULL,
    precio_venta DECIMAL(10,2) NOT NULL, isbn BIGINT NOT NULL, id_pedido INT NOT NULL,
    FOREIGN KEY (isbn) REFERENCES libros(isbn),
    FOREIGN KEY (id_pedido) REFERENCES pedidos(id_pedido),
    UNIQUE (id_pedido,isbn), CHECK(cantidad > 0 AND precio_venta >= 0)
);
