package ec.kadi.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** API de KADI: capa de servicio de la arquitectura Lambda. */
@SpringBootApplication
public class KadiApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(KadiApiApplication.class, args);
    }
}
