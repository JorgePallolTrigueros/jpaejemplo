package modelo;

import java.io.IOException;
import jakarta.servlet.http.*;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods=false)
class GestionLibros {
    @Bean
    ServletRegistrationBean<HttpServlet> catalogo(@org.springframework.context.annotation.Lazy Tienda tienda, JsonMapper json) {
        // El servlet original conserva las consultas. Las escrituras pasan por la API con CSRF.
        var servlet = new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
                res.setContentType("application/json;charset=UTF-8");
                var libros = tienda.libros();
                String tema = req.getParameter("idTema");
                String opcion = req.getParameter("opcion");
                if ("temas".equals(opcion)) {
                    json.writeValue(res.getOutputStream(), libros.stream()
                            .map(l -> java.util.Map.of("idTema",l.temaId(),"descripcion",l.tema())).distinct().toList());
                } else if (opcion == null || "libros".equals(opcion)) {
                    json.writeValue(res.getOutputStream(), libros.stream().filter(l -> tema == null
                            || Integer.toString(l.temaId()).equals(tema)).toList());
                } else res.setStatus(400);
            }
        };
        return new ServletRegistrationBean<>(servlet,"/GestionLibros");
    }
}
