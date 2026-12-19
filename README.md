# jpaejemplo · Librería

Práctica de Java 21 con Spring Boot, un servlet de catálogo, Jakarta Persistence, Hibernate y Spring Security. La librería permite buscar por autor o título, filtrar por tema, elegir cantidades y confirmar pedidos de prueba. No hay pagos ni envíos reales.

## Arranque local

Necesitas JDK 21 y acceso a Maven Central la primera vez. En PowerShell, desde la raíz del repositorio, ejecuta ambos comandos en orden.

```powershell
.\mvnw.cmd -f construcciojpa/pom.xml clean verify
java -jar construcciojpa/target/construcciojpa-1.0.0.jar
```

En Linux y macOS sustituye `.\mvnw.cmd` por `./mvnw`. Abre [la librería](http://127.0.0.1:8086/). El servidor escucha en la interfaz local. Usa datos ficticios. H2 crea una base en memoria con ocho obras de muestra por arranque. Al detener el proceso se pierden las altas y pedidos de esa sesión.

El catálogo y la cesta son públicos. Para confirmar un pedido, registra una cuenta de prueba e inicia sesión. El usuario admite de 3 a 40 letras ASCII, números, puntos, guiones y guiones bajos. La contraseña debe tener entre 12 y 128 caracteres. El alta siempre crea un cliente normal. No hay cuentas ni contraseñas predeterminadas.

## Qué se conserva y qué cambia

Las cinco entidades originales están en [modelo/beans](construcciojpa/src/main/java/modelo/beans). La interfaz de HTML, CSS y JavaScript sustituye a las vistas JSP. Se conserva la ruta de lectura `GET /GestionLibros`, que ahora devuelve JSON. Los formularios y las rutas de escritura anteriores requieren adaptación.

- `GET /api/sesion` indica el usuario actual, su permiso de edición y el token CSRF. Envía ese token en la cabecera `X-CSRF-TOKEN` con las solicitudes de escritura. Solicita uno nuevo al cambiar de sesión.
- `POST /api/registro`, `POST /api/login` y `POST /api/logout` gestionan las cuentas y la sesión. Las contraseñas se almacenan con PBKDF2.
- `POST /api/pedidos` exige sesión. El servidor comprueba cada precio contra el catálogo, rechaza ISBN repetidos y limita cada línea a 25 unidades. La cabecera y las líneas del pedido se guardan en la misma transacción.
- `PUT /api/libros/{isbn}` permite editar la ficha a un administrador. Para habilitar este rol en una base propia, el responsable de la base debe verificar la identidad del usuario y asignarle `admin` en la columna `clientes.tipo_cliente`. Hay que volver a iniciar sesión.

Las pruebas de integración usan H2 y cubren el catálogo, las sesiones, los permisos, la validación de importes y la integridad de los pedidos. [demo.json](demo.json) es la copia de las ocho fichas que usa el portfolio estático. La demo simula el pedido en el navegador sin cuentas ni conexión al servidor.

## MySQL opcional

En una base **nueva y vacía**, ejecuta [esquema.sql](construcciojpa/src/main/resources/esquema.sql). Para cargar la muestra, ejecuta después [libros.sql](construcciojpa/src/main/resources/libros.sql). Configura `DB_URL` (URL JDBC), `DB_USER` y `DB_PASSWORD` fuera del repositorio con una cuenta limitada a esa base.

```sh
java -jar construcciojpa/target/construcciojpa-1.0.0.jar --spring.profiles.active=mysql
```

El perfil MySQL valida las tablas existentes. Se ha probado la aplicación con H2. Antes de usar MySQL, verifica el controlador y el esquema en una instancia de pruebas. Para migrar datos anteriores, trabaja sobre una copia de seguridad, revisa tipos, relaciones y perfiles, y restablece las claves antiguas con el codificador de la aplicación. Sustituye cualquier credencial histórica que siga activa.

Este ejemplo está pensado para uso local. Antes de exponerlo a Internet, configura HTTPS, cookies seguras y límites de solicitudes en el acceso, y revisa cómo se gestionan los datos personales.
