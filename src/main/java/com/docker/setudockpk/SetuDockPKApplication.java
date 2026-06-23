package com.docker.setudockpk;

import com.docker.setudockpk.service.ZeroSetupMobyManager;
import com.docker.setudockpk.util.WebUrlUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

/**
 * SetuDockPK - Zero-Setup Container Runtime Application
 * 
 * This application provides a Docker Desktop/Rancher Desktop-like experience
 * with zero manual setup required from the user.
 */
@SpringBootApplication
public class SetuDockPKApplication {
    
    private static final Logger log = LoggerFactory.getLogger(SetuDockPKApplication.class);
    
    public static void main(String[] args) {
        log.info(" Starting SetuDockPK - Zero-Setup Container Runtime");
        
        try {
            // Start Spring Boot application
            ConfigurableApplicationContext context = SpringApplication.run(SetuDockPKApplication.class, args);
            
            // Get the ZeroSetupMobyManager bean
            ZeroSetupMobyManager mobyManager = context.getBean(ZeroSetupMobyManager.class);
            
            // Start the Moby stack with zero setup
            log.info(" Starting Moby stack with zero setup...");
            boolean success = mobyManager.startMobyStack();
            
            if (success) {
                Environment env = context.getEnvironment();
                String host = WebUrlUtil.resolveHost(env, "localhost");
                int port = WebUrlUtil.resolvePort(env, 8080);
                String baseUrl = WebUrlUtil.buildBaseUrl(host, port);

                log.info(" SetuDockPK started successfully!");
                log.info("🐳 Docker API available at: tcp://localhost:2375");
                log.info("🐳 Docker API available at: unix:///var/run/docker.sock");
                log.info(" Web interface available at: {}", baseUrl);
                
                // Add shutdown hook
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    log.info("🛑 Shutting down SetuDockPK...");
                    mobyManager.shutdown();
                }));
                
            } else {
                log.error(" Failed to start SetuDockPK Moby stack");
                log.error("Please check the logs for more details");
                System.exit(1);
            }
            
        } catch (Exception e) {
            log.error(" Failed to start SetuDockPK: " + e.getMessage(), e);
            System.exit(1);
        }
    }
}
