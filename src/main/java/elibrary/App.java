package elibrary;

import elibrary.model.Library;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootApplication(proxyBeanMethods = false)
public class App {
    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }

    @Bean
    Library library(
            JdbcTemplate jdbc,
            PlatformTransactionManager txManager,
            @Value("${elibrary.data-file:data/library.properties}") String dataFile,
            @Value("${elibrary.demo-enabled:true}") boolean demoEnabled,
            @Value("${elibrary.admin-password:}") String adminPassword,
            @Value("${elibrary.verification-key:${ELIBRARY_VERIFICATION_KEY:}}") String verificationAesKey,
            @Value("${elibrary.verification-hmac-key:${ELIBRARY_VERIFICATION_HMAC_KEY:}}") String verificationHmacKey)
            throws IOException {
        return new Library(jdbc, txManager, Path.of(dataFile), demoEnabled, adminPassword,
                verificationAesKey, verificationHmacKey);
    }
}
