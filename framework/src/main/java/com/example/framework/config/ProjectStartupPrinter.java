package com.example.framework.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Reports readiness only after every startup migration has completed successfully. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectStartupPrinter {

    private final Environment env;

    @EventListener(ApplicationReadyEvent.class)
    public void reportReady() {
        String appName = env.getProperty("spring.application.name", "infra-boot");
        String port = env.getProperty("local.server.port", env.getProperty("server.port", "8080"));
        String contextPath = env.getProperty("server.servlet.context-path", "");
        if (!contextPath.isEmpty() && !contextPath.startsWith("/")) {
            contextPath = "/" + contextPath;
        }
        String[] profiles = env.getActiveProfiles();
        String profile = profiles.length == 0 ? "default" : String.join(",", profiles);
        log.info("服务已就绪: application={} profiles={} url=http://localhost:{}{}", appName, profile, port, contextPath);
    }
}
