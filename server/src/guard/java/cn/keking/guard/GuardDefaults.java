package cn.keking.guard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Adds guard-defaults.properties below every other property source. The settings cannot live in application.properties:
 * startup.sh and the Dockerfile set spring.config.location, so an operator's own copy replaces that file and would drop
 * the opt-in default and every KK_GUARD_* mapping. Not ordered on purpose, so it runs after the config files are loaded.
 */
public class GuardDefaults implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        try {
            environment.getPropertySources()
                    .addLast(new ResourcePropertySource("guardDefaults", "classpath:guard-defaults.properties"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
