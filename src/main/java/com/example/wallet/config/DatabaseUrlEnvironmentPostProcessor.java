package com.example.wallet.config;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Profiles;

/**
 * Hosts such as Render expose {@code DATABASE_URL=postgres://user:pass@host:5432/db}, but JDBC needs
 * {@code jdbc:postgresql://host:5432/db} with credentials passed separately. When the
 * {@code postgres} profile is active this converts the former into the latter, so the same
 * environment variable works locally, in Docker and on the host.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "databaseUrlConversion";
    private static final String ENV_VAR = "DATABASE_URL";
    private static final int DEFAULT_POSTGRES_PORT = 5432;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.acceptsProfiles(Profiles.of("postgres"))) {
            return;
        }
        String raw = environment.getProperty(ENV_VAR);
        convert(raw).ifPresent(props -> environment.getPropertySources()
                .addFirst(new MapPropertySource(SOURCE_NAME, props)));
    }

    /** Returns datasource properties for a {@code postgres://} URL, or empty if no conversion is needed. */
    static Optional<Map<String, Object>> convert(String databaseUrl) {
        if (databaseUrl == null || !(databaseUrl.startsWith("postgres://") || databaseUrl.startsWith("postgresql://"))) {
            return Optional.empty();
        }
        URI uri = URI.create(databaseUrl);
        int port = uri.getPort() == -1 ? DEFAULT_POSTGRES_PORT : uri.getPort();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();

        Map<String, Object> props = new HashMap<>();
        props.put("spring.datasource.url", "jdbc:postgresql://" + uri.getHost() + ":" + port + uri.getRawPath() + query);
        if (uri.getUserInfo() != null) {
            String[] credentials = uri.getUserInfo().split(":", 2);
            props.put("spring.datasource.username", credentials[0]);
            if (credentials.length == 2) {
                props.put("spring.datasource.password", credentials[1]);
            }
        }
        return Optional.of(props);
    }
}
