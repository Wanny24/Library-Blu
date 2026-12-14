package elibrary.model;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
public class DatabaseConfiguration {
    @Bean(destroyMethod = "close")
    DataSource dataSource(
            Environment env,
            @Value("${spring.datasource.url:}") String configuredUrl,
            @Value("${spring.datasource.username:postgres}") String configuredUser,
            @Value("${spring.datasource.password:}") String configuredPassword,
            @Value("${spring.datasource.hikari.maximum-pool-size:5}") int maxPoolSize,
            @Value("${spring.datasource.hikari.minimum-idle:1}") int minIdle,
            @Value("${spring.datasource.hikari.connection-timeout:30000}") long connectionTimeoutMs) {
        ConnectionSettings settings = resolveConnection(env, configuredUrl, configuredUser, configuredPassword);

        HikariConfig config = new HikariConfig();
        config.setDriverClassName("org.postgresql.Driver");
        config.setJdbcUrl(settings.jdbcUrl());
        config.setUsername(settings.username());
        config.setPassword(settings.password());
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(connectionTimeoutMs);
        config.setPoolName("elibrary-postgres");
        return new HikariDataSource(config);
    }

    private static ConnectionSettings resolveConnection(
            Environment env, String configuredUrl, String configuredUser, String configuredPassword) {
        String pgHost = trimToEmpty(env.getProperty("PGHOST"));
        if (!pgHost.isEmpty()) {
            String pgPort = firstNonEmpty(env.getProperty("PGPORT"), "5432");
            String pgDatabase = firstNonEmpty(env.getProperty("PGDATABASE"), "railway");
            String pgUser = firstNonEmpty(env.getProperty("PGUSER"), configuredUser, "postgres");
            String pgPassword = firstNonEmpty(env.getProperty("PGPASSWORD"), configuredPassword);
            String url = "jdbc:postgresql://" + pgHost + ":" + pgPort + "/" + pgDatabase + "?currentSchema=elibrary";
            return new ConnectionSettings(url, pgUser, pgPassword);
        }

        String databaseUrl = firstNonEmpty(
                env.getProperty("DATABASE_URL"),
                env.getProperty("DATABASE_PUBLIC_URL"));
        if (!databaseUrl.isEmpty()) {
            return parseDatabaseUrl(databaseUrl, configuredUser, configuredPassword);
        }

        if (hasJdbcHost(configuredUrl)) {
            return new ConnectionSettings(configuredUrl, configuredUser, configuredPassword);
        }

        throw new IllegalStateException(
                "Konfigurasi PostgreSQL belum lengkap. Setel PGHOST/PGPORT/PGDATABASE/PGUSER/PGPASSWORD atau DATABASE_URL.");
    }

    static ConnectionSettings parseDatabaseUrl(String rawUrl, String fallbackUser, String fallbackPassword) {
        if (rawUrl.startsWith("jdbc:postgresql://")) {
            return new ConnectionSettings(ensureSchemaParam(rawUrl), fallbackUser, fallbackPassword);
        }
        String normalized = rawUrl.startsWith("postgres://")
                ? "postgresql://" + rawUrl.substring("postgres://".length())
                : rawUrl;
        URI uri = URI.create(normalized);
        String host = uri.getHost();
        if (host == null || host.isEmpty()) {
            throw new IllegalStateException("DATABASE_URL tidak valid: host PostgreSQL kosong.");
        }
        int port = uri.getPort() > 0 ? uri.getPort() : 5432;
        String path = uri.getRawPath();
        String database = (path != null && path.length() > 1) ? path.substring(1) : "railway";

        String username = fallbackUser;
        String password = fallbackPassword;
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null && !userInfo.isEmpty()) {
            int colon = userInfo.indexOf(':');
            if (colon >= 0) {
                username = decode(userInfo.substring(0, colon));
                password = decode(userInfo.substring(colon + 1));
            } else {
                username = decode(userInfo);
            }
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://")
                .append(host).append(':').append(port).append('/').append(database);
        String query = uri.getRawQuery();
        if (query != null && !query.isEmpty()) {
            jdbc.append('?').append(query);
        }
        return new ConnectionSettings(ensureSchemaParam(jdbc.toString()), username, password);
    }

    private static String ensureSchemaParam(String jdbcUrl) {
        if (jdbcUrl.contains("currentSchema=")) {
            return jdbcUrl;
        }
        return jdbcUrl + (jdbcUrl.contains("?") ? "&" : "?") + "currentSchema=elibrary";
    }

    private static boolean hasJdbcHost(String jdbcUrl) {
        if (jdbcUrl == null || !jdbcUrl.startsWith("jdbc:postgresql://")) {
            return false;
        }
        String rest = jdbcUrl.substring("jdbc:postgresql://".length());
        int slash = rest.indexOf('/');
        String authority = slash >= 0 ? rest.substring(0, slash) : rest;
        int colon = authority.indexOf(':');
        String host = colon >= 0 ? authority.substring(0, colon) : authority;
        return !host.isBlank();
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    record ConnectionSettings(String jdbcUrl, String username, String password) {}
}
