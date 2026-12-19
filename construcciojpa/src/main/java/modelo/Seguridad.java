package modelo;

import jakarta.persistence.EntityManager;
import modelo.beans.Cliente;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.*;
import org.springframework.security.web.SecurityFilterChain;

import static jakarta.servlet.DispatcherType.*;
import static org.springframework.http.HttpMethod.*;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class Seguridad {
    @Bean
    PasswordEncoder claves() {
        return new Pbkdf2PasswordEncoder("", 16, 600_000,
                Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256);
    }

    @Bean
    UserDetailsService cuentas(EntityManager db) {
        return usuario -> {
            Cliente c = db.find(Cliente.class, usuario.toLowerCase(java.util.Locale.ROOT));
            if (c == null || c.getPassword() == null || !c.getPassword().matches("[a-f0-9]{96}")) {
                throw new UsernameNotFoundException("Cuenta no disponible");
            }
            return User.withUsername(c.getUsuario()).password(c.getPassword())
                    .roles("admin".equals(c.getTipoCliente()) ? "ADMIN" : "CLIENTE").build();
        };
    }

    @Bean
    SecurityFilterChain reglas(HttpSecurity http) throws Exception {
        return http.requestCache(c -> c.disable())
                .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives(
                        "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; "
                        + "connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'")))
                .authorizeHttpRequests(a -> a
                        .dispatcherTypeMatchers(ERROR, FORWARD).permitAll()
                        .requestMatchers(GET, "/", "/index.html", "/libreria.css", "/libreria.js",
                                "/modo.js", "/arte/*.svg", "/GestionLibros", "/api/sesion").permitAll()
                        .requestMatchers(POST, "/api/registro").permitAll()
                        .requestMatchers(POST, "/api/pedidos").authenticated()
                        .requestMatchers(PUT, "/api/libros/{isbn}").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> res.setStatus(401))
                        .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
                .formLogin(f -> f.loginPage("/").loginProcessingUrl("/api/login")
                        .successHandler((req,res,auth) -> res.setStatus(204))
                        .failureHandler((req,res,ex) -> res.setStatus(401)))
                .logout(l -> l.logoutUrl("/api/logout").deleteCookies("LIBROSSESSION")
                        .logoutSuccessHandler((req,res,auth) -> res.setStatus(204)))
                .build();
    }
}
