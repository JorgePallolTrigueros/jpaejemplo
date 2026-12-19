package modelo;

import java.net.*;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
class LibreriaTests {
    @LocalServerPort int puerto;
    @Autowired JdbcTemplate db;
    @Autowired JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    private final String usuario = "cliente" + UUID.randomUUID().toString().substring(0,8);
    private final String clave = UUID.randomUUID().toString();
    private final String alta = """
            {"usuario":"%s","clave":"%s","nombre":"Cliente","apellidos":"Prueba","direccion":"Entrega ficticia"}
            """.formatted(usuario, clave).strip();
    private static final String LINEA = """
            {"isbn":9788400000004, "cantidad":2, "precio":18.50}
            """;
    private static final String PEDIDO = "{\"lineas\":[" + LINEA + "]}";

    private HttpResponse<String> llamar(String ruta, String metodo, String datos, String csrf) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta));
        if (csrf != null) req.header("X-CSRF-TOKEN", csrf);
        if (datos != null) req.header("Content-Type", ruta.endsWith("/login") ?
                "application/x-www-form-urlencoded" : "application/json");
        req.method(metodo,datos == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(datos));
        return http.send(req.build(),HttpResponse.BodyHandlers.ofString());
    }
    private String token() throws Exception {
        return json.readTree(llamar("/api/sesion","GET",null,null).body()).get("csrf").asString();
    }
    private String entrar(boolean admin) throws Exception {
        var antes = token();
        assertEquals(201,llamar("/api/registro","POST",alta,antes).statusCode());
        var hash = db.queryForObject("SELECT password FROM clientes WHERE usuario=?",String.class,usuario);
        assertNotEquals(clave,hash);
        if (admin) db.update("UPDATE clientes SET tipo_cliente='admin' WHERE usuario=?",usuario);
        assertEquals(204,llamar("/api/login","POST","username="+usuario+"&password="+clave,antes).statusCode());
        assertEquals(403,llamar("/api/pedidos","POST",PEDIDO,antes).statusCode());
        return token();
    }

    @Test void catalogoPublicoYTemas() throws Exception {
        var respuesta = llamar("/GestionLibros","GET",null,null);
        assertEquals(200,respuesta.statusCode());
        assertEquals(8,json.readTree(respuesta.body()).size());
        assertTrue(respuesta.headers().firstValue("Content-Security-Policy").orElse("").contains("frame-ancestors 'none'"));
        assertEquals(3,json.readTree(llamar("/GestionLibros?opcion=temas","GET",null,null).body()).size());
        assertEquals(2,json.readTree(llamar("/GestionLibros?opcion=libros&idTema=3","GET",null,null).body()).size());
    }

    @Test void compraConImportesDelCatalogoYSesionRevocable() throws Exception {
        var csrf = entrar(false);
        var recibo = llamar("/api/pedidos","POST",PEDIDO,csrf);
        assertEquals(201,recibo.statusCode());
        assertEquals(37,json.readTree(recibo.body()).get("total").asDouble());
        assertEquals(1,db.queryForObject("SELECT count(*) FROM lineas_pedido l join pedidos p on p.id_pedido=l.id_pedido WHERE usuario=? AND cantidad=2 AND precio_venta=18.50",Integer.class,usuario));
        assertEquals(204,llamar("/api/logout","POST",null,csrf).statusCode());
        assertNull(json.readTree(llamar("/api/sesion","GET",null,null).body()).get("usuario").asString(null));
    }

    @Test void laCuentaPublicaNoPuedeAsignarsePermisos() throws Exception {
        assertEquals(403,llamar("/api/registro","POST",alta,null).statusCode());
        assertEquals(400,llamar("/api/registro","POST",alta.replace("}",",\"tipoCliente\":\"admin\"}"),token()).statusCode());
        var csrf = entrar(false);
        assertEquals(403,llamar("/api/libros/9788400000004","PUT","{}",csrf).statusCode());
        assertEquals(409,llamar("/api/registro","POST",alta,csrf).statusCode());
    }

    @Test void actualizacionRestringida() throws Exception {
        var cambio = """
                {"titulo":"Luz oblicua","autor":"Ciro Gil","paginas":140,"precio":24.00,"temaId":2}
                """;
        assertEquals(200,llamar("/api/libros/9788400000011","PUT",cambio,entrar(true)).statusCode());
    }

    @Test void datosInvalidosNoGeneranPedidosParciales() throws Exception {
        var csrf = entrar(false);
        for (String lineas : List.of("", LINEA+","+LINEA, LINEA.replace("18.50","0.01"),
                LINEA.replace(":2,",":0,"),LINEA+","+LINEA.replace("9788400000004","999"))) {
            int estado = llamar("/api/pedidos","POST","{\"lineas\":["+lineas+"]}",csrf).statusCode();
            assertTrue(estado==400 || estado==409);
        }
        assertEquals(0,db.queryForObject("SELECT count(*) FROM pedidos WHERE usuario=?",Integer.class,usuario));
    }

    @ParameterizedTest
    @ValueSource(strings={"/GestionCarrito?opcion=comprar","/GestionCRUD?crud=modificar","/TestJPA","/api/pedidos","/esquema.sql"})
    void getNoModificaPedidosNiExponeRecursos(String ruta) throws Exception {
        assertEquals(401,llamar(ruta,"GET",null,null).statusCode());
    }
}
