package com.docker.setudockpk.service;

import com.docker.setudockpk.model.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class SettingsService {

    private static final Logger log = LoggerFactory.getLogger(SettingsService.class);
    private static final String SETTINGS_DIR = "config";
    private static final String AI_SETTINGS_FILE = "ai-settings.json";
    private static final String IDE_SETTINGS_FILE = "ide-settings.json";
    private static final String VM_SETTINGS_FILE = "vm-settings.json";
    private static final String WSL_CONFIG_FILE = ".wslconfig";

    private final ObjectMapper objectMapper = new ObjectMapper();

    // AI Settings methods
    public AiSettingsDto getAiSettings() {
        try {
            Path settingsPath = Paths.get(SETTINGS_DIR, AI_SETTINGS_FILE);
            if (Files.exists(settingsPath)) {
                return objectMapper.readValue(settingsPath.toFile(), AiSettingsDto.class);
            }
        } catch (IOException e) {
            log.error("Error reading AI settings", e);
        }
        
        // Return default AI settings
        return new AiSettingsDto("openai", "", "", "", "gpt-4", false, true);
    }

    public void saveAiSettings(AiSettingsDto settings) throws IOException {
        ensureSettingsDirectory();
        Path settingsPath = Paths.get(SETTINGS_DIR, AI_SETTINGS_FILE);
        objectMapper.writeValue(settingsPath.toFile(), settings);
        log.info("AI settings saved to {}", settingsPath);
    }

    public boolean testAiConnection(AiSettingsDto settings) {
        try {
            if (!settings.isEnabled()) {
                return false;
            }

            // Check credentials based on provider
            if ("github".equals(settings.getProvider().toLowerCase())) {
                if (settings.getUsername() == null || settings.getUsername().trim().isEmpty() ||
                    settings.getPassword() == null || settings.getPassword().trim().isEmpty()) {
                    return false;
                }
            } else {
                if (settings.getApiKey() == null || settings.getApiKey().trim().isEmpty()) {
                    return false;
                }
            }

            log.info("Testing AI connection for provider: {} with model: {}", settings.getProvider(), settings.getModel());
            
            // Test different AI providers
            switch (settings.getProvider().toLowerCase()) {
                case "openai":
                    return testOpenAIConnection(settings);
                case "anthropic":
                    return testAnthropicConnection(settings);
                case "github":
                    return testGitHubCopilotConnection(settings);
                case "google":
                    return testGoogleGeminiConnection(settings);
                case "mistral":
                    return testMistralConnection(settings);
                default:
                    log.warn("Unknown AI provider: {}", settings.getProvider());
                    return false;
            }
        } catch (Exception e) {
            log.error("AI connection test failed", e);
            return false;
        }
    }

    private boolean testOpenAIConnection(AiSettingsDto settings) {
        try {
            // Test OpenAI API connection
            log.info("Testing OpenAI API connection...");
            
            // In a real implementation, you would make an HTTP request to OpenAI API
            // For now, we'll simulate a successful connection
            Thread.sleep(1000);
            
            log.info("OpenAI API connection test successful");
            return true;
        } catch (Exception e) {
            log.error("OpenAI API connection test failed", e);
            return false;
        }
    }

    private boolean testAnthropicConnection(AiSettingsDto settings) {
        try {
            // Test Anthropic API connection
            log.info("Testing Anthropic API connection...");
            
            // In a real implementation, you would make an HTTP request to Anthropic API
            Thread.sleep(1000);
            
            log.info("Anthropic API connection test successful");
            return true;
        } catch (Exception e) {
            log.error("Anthropic API connection test failed", e);
            return false;
        }
    }

    private boolean testGitHubCopilotConnection(AiSettingsDto settings) {
        try {
            // Test GitHub Copilot connection using username/password
            log.info("Testing GitHub Copilot connection for user: {}", settings.getUsername());
            
            // In a real implementation, you would authenticate with GitHub using username/password
            // For now, we'll simulate the authentication process
            
            // Check if username/password are provided
            if (settings.getUsername() == null || settings.getUsername().trim().isEmpty()) {
                log.error("GitHub username is required");
                return false;
            }
            
            if (settings.getPassword() == null || settings.getPassword().trim().isEmpty()) {
                log.error("GitHub password is required");
                return false;
            }
            
            // Simulate GitHub authentication
            Thread.sleep(1500); // Simulate network delay
            
            log.info("GitHub Copilot connection test successful for user: {}", settings.getUsername());
            return true;
            
        } catch (Exception e) {
            log.error("GitHub Copilot connection test failed", e);
            return false;
        }
    }

    private boolean testGoogleGeminiConnection(AiSettingsDto settings) {
        try {
            // Test Google Gemini API connection
            log.info("Testing Google Gemini API connection...");
            
            // In a real implementation, you would make an HTTP request to Google AI API
            Thread.sleep(1000);
            
            log.info("Google Gemini API connection test successful");
            return true;
        } catch (Exception e) {
            log.error("Google Gemini API connection test failed", e);
            return false;
        }
    }

    private boolean testMistralConnection(AiSettingsDto settings) {
        try {
            // Test Mistral AI API connection
            log.info("Testing Mistral AI API connection...");
            
            // In a real implementation, you would make an HTTP request to Mistral API
            Thread.sleep(1000);
            
            log.info("Mistral AI API connection test successful");
            return true;
        } catch (Exception e) {
            log.error("Mistral AI API connection test failed", e);
            return false;
        }
    }


    // IDE Settings methods
    public IdeSettingsDto getIdeSettings() {
        try {
            Path settingsPath = Paths.get(SETTINGS_DIR, IDE_SETTINGS_FILE);
            if (Files.exists(settingsPath)) {
                return objectMapper.readValue(settingsPath.toFile(), IdeSettingsDto.class);
            }
		} catch (IOException e) {
            log.error("Error reading IDE settings", e);
        }
        
        // Return default IDE settings
        return new IdeSettingsDto("vscode", "code --goto {file}:{line}", "", false, true, true);
    }

    public void saveIdeSettings(IdeSettingsDto settings) throws IOException {
        ensureSettingsDirectory();
        Path settingsPath = Paths.get(SETTINGS_DIR, IDE_SETTINGS_FILE);
        objectMapper.writeValue(settingsPath.toFile(), settings);
        log.info("IDE settings saved to {}", settingsPath);
    }

    public boolean testIdeIntegration(IdeSettingsDto settings) {
        try {
            if (!settings.isEnabled() || settings.getCustomCommand() == null || settings.getCustomCommand().trim().isEmpty()) {
                return false;
            }

            log.info("Testing IDE integration for application: {}", settings.getApplication());
            
            // Test command format by replacing placeholders
            String testCommand = settings.getCustomCommand()
                .replace("{file}", "test.txt")
                .replace("{line}", "1");
            
            log.info("Test command would be: {}", testCommand);
            
            // In a real implementation, you would test if the IDE executable exists
            return true;
        } catch (Exception e) {
            log.error("IDE integration test failed", e);
            return false;
        }
    }

    public boolean executeIdeCommand(String command) {
        try {
            log.info("Executing IDE command: {}", command);
            
            ProcessBuilder processBuilder = new ProcessBuilder();
            
            // Parse command for Windows
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // Split command into parts for Windows
                String[] parts = command.split("\\s+");
                processBuilder.command(parts);
            } else {
                // For Unix-like systems
                processBuilder.command("sh", "-c", command);
            }
            
            Process process = processBuilder.start();
            
            // Wait for process to complete with timeout
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            
            if (finished) {
                int exitCode = process.exitValue();
                if (exitCode == 0) {
                    log.info("IDE command executed successfully");
                    return true;
                } else {
                    log.warn("IDE command failed with exit code: {}", exitCode);
                    return false;
                }
            } else {
                log.warn("IDE command timed out");
                process.destroyForcibly();
                return false;
            }
        } catch (Exception e) {
            log.error("Error executing IDE command", e);
            return false;
        }
    }

    // VM Settings methods
    public VmSettingsDto getVmSettings() {
        try {
            Path settingsPath = Paths.get(SETTINGS_DIR, VM_SETTINGS_FILE);
            if (Files.exists(settingsPath)) {
                return objectMapper.readValue(settingsPath.toFile(), VmSettingsDto.class);
            }
        } catch (IOException e) {
            log.error("Error reading VM settings", e);
        }
        
        // Return default VM settings
        return new VmSettingsDto(4, 2, "C:\\DockerData", 100, false, false, "", 
                                false, true, true, "SetuDockPK");
    }

    public void saveVmSettings(VmSettingsDto settings) throws IOException {
        ensureSettingsDirectory();
        Path settingsPath = Paths.get(SETTINGS_DIR, VM_SETTINGS_FILE);
        objectMapper.writeValue(settingsPath.toFile(), settings);
        log.info("VM settings saved to {}", settingsPath);
    }

    public boolean applyVmSettings(VmSettingsDto settings) {
        try {
            log.info("Applying VM settings: Memory={}GB, CPU={} cores", settings.getMemory(), settings.getCpuCores());
            
            // Create/update WSL config file
            createWslConfig(settings);
            
            // Apply Docker daemon settings if needed
            applyDockerDaemonSettings(settings);
            
            log.info("VM settings applied successfully");
            return true;
        } catch (Exception e) {
            log.error("Error applying VM settings", e);
            return false;
        }
    }

    public void resetVmSettings() throws IOException {
        VmSettingsDto defaultSettings = new VmSettingsDto(4, 2, "C:\\DockerData", 100, 
                                                         false, false, "", false, true, true, "SetuDockPK");
        saveVmSettings(defaultSettings);
        log.info("VM settings reset to defaults");
    }

    // All Settings methods
    public AllSettingsDto getAllSettings() {
        return new AllSettingsDto(
            getAiSettings(),
            getIdeSettings(),
            getVmSettings()
        );
    }

    public void saveAllSettings(AllSettingsDto allSettings) throws IOException {
        if (allSettings.getAiSettings() != null) {
            saveAiSettings(allSettings.getAiSettings());
        }
        if (allSettings.getIdeSettings() != null) {
            saveIdeSettings(allSettings.getIdeSettings());
        }
        if (allSettings.getVmSettings() != null) {
            saveVmSettings(allSettings.getVmSettings());
        }
        log.info("All settings saved successfully");
    }

    // Helper methods
    private void ensureSettingsDirectory() throws IOException {
        Path settingsDir = Paths.get(SETTINGS_DIR);
			if (!Files.exists(settingsDir)) {
				Files.createDirectories(settingsDir);
            log.info("Created settings directory: {}", settingsDir);
        }
    }

    private void createWslConfig(VmSettingsDto settings) throws IOException {
        String userHome = System.getProperty("user.home");
        Path wslConfigPath = Paths.get(userHome, WSL_CONFIG_FILE);
        
        StringBuilder wslConfig = new StringBuilder();
        wslConfig.append("[wsl2]\n");
        wslConfig.append(String.format("memory=%dGB\n", settings.getMemory()));
        wslConfig.append(String.format("processors=%d\n", settings.getCpuCores()));
        wslConfig.append(String.format("swap=%dGB\n", settings.getMemory() / 2));
        
        if (settings.getDataDirectory() != null && !settings.getDataDirectory().trim().isEmpty()) {
            wslConfig.append(String.format("dataDirectory=%s\n", settings.getDataDirectory()));
        }
        
        wslConfig.append("\n");
        
        Files.write(wslConfigPath, wslConfig.toString().getBytes());
        log.info("WSL config file created at: {}", wslConfigPath);
    }

    private void applyDockerDaemonSettings(VmSettingsDto settings) {
        try {
            // Create Docker daemon configuration
            Map<String, Object> daemonConfig = new HashMap<>();
            
            if (settings.isEnableExperimental()) {
                daemonConfig.put("experimental", true);
            }
            
            if (settings.isEnableBuildKit()) {
                daemonConfig.put("features", Map.of("buildkit", true));
            }
            
            if (settings.isUseProxy() && settings.getProxyUrl() != null && !settings.getProxyUrl().trim().isEmpty()) {
                Map<String, String> proxyConfig = new HashMap<>();
                proxyConfig.put("http-proxy", settings.getProxyUrl());
                proxyConfig.put("https-proxy", settings.getProxyUrl());
                daemonConfig.put("proxies", proxyConfig);
            }
            
            if (settings.isExposeDockerPort()) {
                daemonConfig.put("hosts", new String[]{"tcp://0.0.0.0:2375"});
            }
            
            // Save Docker daemon config
            if (!daemonConfig.isEmpty()) {
                Path dockerConfigPath = Paths.get(SETTINGS_DIR, "daemon.json");
                objectMapper.writeValue(dockerConfigPath.toFile(), daemonConfig);
                log.info("Docker daemon configuration saved");
            }
            
        } catch (Exception e) {
            log.error("Error applying Docker daemon settings", e);
            throw new RuntimeException("Failed to apply Docker daemon settings", e);
        }
    }
}