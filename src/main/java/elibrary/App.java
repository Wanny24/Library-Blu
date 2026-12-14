package elibrary;

import elibrary.model.Library;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication(proxyBeanMethods = false)
public class App {
    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }

    @Bean
    Library library(@Value("${elibrary.data-file}") String dataFile,
            @Value("${elibrary.demo-enabled:true}") boolean demoEnabled,
            @Value("${elibrary.admin-password:}") String adminPassword) throws IOException {
        return new Library(Path.of(dataFile), demoEnabled, adminPassword);
    }
}
