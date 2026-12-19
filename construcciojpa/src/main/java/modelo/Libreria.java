package modelo;

import java.util.UUID;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

@SpringBootApplication
public class Libreria {
    public static void main(String[] args) {
        SpringApplication.run(Libreria.class, args);
    }

    @Bean
    jakarta.persistence.EntityManager entidades(jakarta.persistence.EntityManagerFactory factory) {
        return org.springframework.orm.jpa.SharedEntityManagerCreator.createSharedEntityManager(factory);
    }

    @Profile("!mysql")
    @Bean(destroyMethod = "shutdown")
    EmbeddedDatabase muestra() {
        return new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2)
                .setName("libros_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE")
                .setScriptEncoding("UTF-8").addScript("classpath:esquema.sql")
                .addScript("classpath:libros.sql").build();
    }
}
