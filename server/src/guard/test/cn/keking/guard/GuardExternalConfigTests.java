package cn.keking.guard;

import cn.keking.ServerMain;
import cn.keking.config.ConfigConstants;
import com.guardcore.config.SecurityConfig;
import com.guardcore.spring.GuardMiddleware;
import kotlin.Pair;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Operators start kkFileView with -Dspring.config.location pointing at their own application.properties, which replaces
 * the shipped one. The guard must stay off when that file does not mention it, the KK_GUARD_* variables must still work,
 * and what the operator sets must win over the defaults.
 */
class GuardExternalConfigTests {

    @TempDir
    Path directory;

    @Configuration(proxyBeanMethods = false)
    static class NoApplication {
    }

    private ConfigurableApplicationContext start(SpringApplicationBuilder application, String file, Map<String, Object> variables)
            throws IOException {
        Path config = Files.writeString(directory.resolve("application.properties"), "server.port=0\n" + file + "\n");
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
        return application.environment(environment)
                .run("--spring.config.location=" + config, "--spring.main.lazy-initialization=true");
    }

    @ParameterizedTest(name = "file [{0}], variable [{1}]: {2} = {3}")
    @CsvSource(delimiter = '|', textBlock = """
            ''                       | ''                            | guard.enabled                                       | false
            ''                       | KK_GUARD_ENABLED=true         | guard.enabled                                       | true
            guard.enabled=true       | ''                            | guard.enabled                                       | true
            guard.enabled=true       | KK_GUARD_ADMIN_KEY=s3cret     | guard.kk.admin-key                                  | s3cret
            guard.enabled=true       | KK_GUARD_PASSIVE_MODE=true    | guard.passive-mode                                  | true
            guard.enabled=true       | KK_GUARD_RATE_LIMIT_PREVIEW=7 | guard.endpoint-rate-limits[/onlinePreview].requests | 7
            guard.enabled=true       | ''                            | guard.rate-limit                                    | 600
            guard.rate-limit=42      | ''                            | guard.rate-limit                                    | 42
            guard.passive-mode=false | KK_GUARD_PASSIVE_MODE=true    | guard.passive-mode                                  | false
            """)
    void effectiveSetting(String file, String variable, String setting, String expected) throws Exception {
        String[] pair = variable.split("=");
        Map<String, Object> variables = variable.isEmpty() ? Map.of() : Map.of(pair[0], pair[1]);
        SpringApplicationBuilder settingsOnly = new SpringApplicationBuilder(NoApplication.class).web(WebApplicationType.NONE);
        try (ConfigurableApplicationContext context = start(settingsOnly, file, variables)) {
            assertEquals(expected, context.getEnvironment().getProperty(setting));
        }
    }

    @Test
    void applicationRegistersNoGuardWhenTheFileDoesNotMentionIt() throws Exception {
        try (ConfigurableApplicationContext context = start(new SpringApplicationBuilder(ServerMain.class), "", Map.of())) {
            assertEquals(0, context.getBeanNamesForType(GuardMiddleware.class).length);
        }
    }

    @Test
    void enabledApplicationUsesTheVariablesAndTheDefaults() throws Exception {
        Map<String, Object> variables = Map.of("KK_GUARD_ADMIN_KEY", "s3cret", "KK_GUARD_RATE_LIMIT_PREVIEW", "7");
        try (ConfigurableApplicationContext context = start(new SpringApplicationBuilder(ServerMain.class), "guard.enabled=true", variables)) {
            SecurityConfig config = context.getBean(SecurityConfig.class);
            assertEquals(new Pair<>(7, 60), config.getEndpointRateLimits().get("/onlinePreview"));
            assertEquals(600, config.getRateLimit());

            context.getBean(ConfigConstants.class); // the controller reads its static settings, which lazy start-up leaves empty
            assertEquals(403, createFolder(context));
            assertEquals(200, createFolder(context, "X-KK-Admin-Key", "s3cret"));
        }
    }

    private static int createFolder(ConfigurableApplicationContext context, String... extraHeader) throws Exception {
        String port = context.getEnvironment().getProperty("local.server.port");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/createFolder"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("folderName=a"));
        if (extraHeader.length > 0) {
            request.headers(extraHeader);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
