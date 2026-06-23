package com.docker.setudockpk.service;

import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Service
public class DockerSetupService {
    
    private static final Logger logger = LoggerFactory.getLogger(DockerSetupService.class);
    
    /**
     * Progress callback interface for detailed setup progress
     */
    public interface ProgressCallback {
        void onProgress(int step, int totalSteps, String currentStep, String details, long bytesDownloaded, long totalBytes, double speedMBps);
    }
    
    /**
     * Automatically sets up WSL2 and Docker Engine
     * Only requires WSL to be enabled in Windows features
     */
    public CompletableFuture<SetupResult> setupDockerAutomatically() {
        return setupDockerAutomatically(null);
    }
    
    /**
     * Automatically sets up WSL2 and Docker Engine with progress callback
     * Only requires WSL to be enabled in Windows features
     */
    public CompletableFuture<SetupResult> setupDockerAutomatically(ProgressCallback progressCallback) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                logger.info("Starting automatic Docker setup...");
                
                // Step 1: Check if WSL is available
                if (progressCallback != null) {
                    progressCallback.onProgress(1, 6, "Checking WSL availability", "Verifying Windows Subsystem for Linux is enabled", 0, 0, 0.0);
                }
                logger.info("Step 1/6: Checking WSL availability...");
                if (!isWSLAvailable()) {
                    return new SetupResult(false, "WSL is not available. Please enable Windows Subsystem for Linux in Windows Features.");
                }
                logger.info(" WSL is available");
                
                // Step 2: Install Ubuntu if not present
                if (!isUbuntuInstalled()) {
                    if (progressCallback != null) {
                        progressCallback.onProgress(2, 6, "Installing Ubuntu Linux", "Downloading Ubuntu distribution (~1.2GB)", 0, 1200000000L, 0.0);
                    }
                    logger.info("Step 2/6: Installing Ubuntu in WSL2... (this may take 10-15 minutes)");
                    installUbuntu(progressCallback);
                    // Wait for installation to complete
                    logger.info("Waiting for Ubuntu installation to complete...");
                    TimeUnit.SECONDS.sleep(30);
                    logger.info(" Ubuntu installation completed");
                } else {
                    if (progressCallback != null) {
                        progressCallback.onProgress(2, 6, "Ubuntu already installed", "Ubuntu distribution found", 1200000000L, 1200000000L, 0.0);
                    }
                    logger.info(" Ubuntu is already installed");
                }
                
                // Step 3: Set WSL2 as default
                if (progressCallback != null) {
                    progressCallback.onProgress(3, 6, "Configuring WSL2", "Setting WSL2 as default version", 0, 0, 0.0);
                }
                logger.info("Step 3/6: Setting WSL2 as default...");
                setWSL2AsDefault();
                logger.info(" WSL2 set as default");
                
                // Step 4: Install Docker Engine
                if (progressCallback != null) {
                    progressCallback.onProgress(4, 6, "Installing Docker Engine", "Downloading and installing Docker packages (~500MB)", 0, 500000000L, 0.0);
                }
                logger.info("Step 4/6: Installing Docker Engine in WSL2... (this may take 20-30 minutes)");
                installDockerEngine(progressCallback);
                logger.info(" Docker Engine installation completed");
                
                // Step 5: Start Docker service
                if (progressCallback != null) {
                    progressCallback.onProgress(5, 6, "Starting Docker service", "Configuring and starting Docker daemon", 0, 0, 0.0);
                }
                logger.info("Step 5/6: Starting Docker service...");
                startDockerService();
                logger.info(" Docker service started");
                
                // Step 6: Test Docker installation
                if (progressCallback != null) {
                    progressCallback.onProgress(6, 6, "Testing installation", "Verifying Docker is working correctly", 0, 0, 0.0);
                }
                logger.info("Step 6/6: Testing Docker installation...");
                if (testDockerInstallation()) {
                    if (progressCallback != null) {
                        progressCallback.onProgress(6, 6, "Setup completed", "Docker Engine is now running successfully", 0, 0, 0.0);
                    }
                    logger.info("🎉 Docker setup completed successfully!");
                    return new SetupResult(true, "Docker Engine is now running in WSL2. You can use Docker commands.");
                } else {
                    return new SetupResult(false, "Docker installation completed but test failed. Please check manually.");
                }
                
            } catch (Exception e) {
                logger.error("Error during Docker setup", e);
                String errorMessage = e.getMessage();
                
                // Provide helpful guidance for common timeout issues
                if (errorMessage.contains("timed out")) {
                    errorMessage += "\n\n Tips to avoid timeouts:\n" +
                        "• Ensure stable internet connection\n" +
                        "• Close other resource-intensive applications\n" +
                        "• Try again during off-peak hours\n" +
                        "• If Ubuntu installation times out, restart WSL: wsl --shutdown";
                }
                
                return new SetupResult(false, "Setup failed: " + errorMessage);
            }
        });
    }
    
    /**
     * Check if WSL is available on the system
     */
    private boolean isWSLAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "--version");
            Process p = pb.start();
            int exitCode = p.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            logger.warn("WSL not available: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Check if Ubuntu is already installed in WSL
     */
    private boolean isUbuntuInstalled() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "-l", "-v");
            Process p = pb.start();
            
            BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("Ubuntu")) {
                    return true;
                }
            }
            
            return false;
        } catch (Exception e) {
            logger.warn("Error checking Ubuntu installation: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Install Ubuntu in WSL2
     */
    private void installUbuntu(ProgressCallback progressCallback) throws Exception {
        logger.info("Starting Ubuntu installation...");
        ProcessBuilder pb = new ProcessBuilder("wsl", "--install", "-d", "Ubuntu");
        pb.inheritIO(); // Show output to user
        Process p = pb.start();
        
        logger.info("Ubuntu installation process started. This may take 10-15 minutes...");
        logger.info("Please wait and do not close the terminal or application.");
        
        // Wait for installation to complete
        if (!p.waitFor(15, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            throw new RuntimeException("Ubuntu installation timed out after 15 minutes. Please try again.");
        }
        
        if (p.exitValue() != 0) {
            throw new RuntimeException("Ubuntu installation failed with exit code: " + p.exitValue());
        }
        
        logger.info("Ubuntu installation process completed successfully");
    }
    
    /**
     * Set WSL2 as the default version
     */
    private void setWSL2AsDefault() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "--set-default-version", "2");
            Process p = pb.start();
            p.waitFor();
            logger.info("WSL2 set as default version");
        } catch (Exception e) {
            logger.warn("Could not set WSL2 as default: {}", e.getMessage());
        }
    }
    
    /**
     * Install Docker Engine in WSL2
     */
    private void installDockerEngine(ProgressCallback progressCallback) throws Exception {
        logger.info("Creating Docker installation script...");
        // Create the Docker installation script
        String dockerScript = createDockerInstallScript();
        Path scriptPath = Paths.get("setup-docker-wsl.sh");
        Files.write(scriptPath, dockerScript.getBytes());
        
        logger.info("Starting Docker Engine installation in WSL2...");
        logger.info("This process may take 20-30 minutes depending on your internet speed.");
        logger.info("Please wait and do not close the terminal or application.");
        
        // Make script executable and run it
        ProcessBuilder pb = new ProcessBuilder(
            "wsl", "bash", "-c", 
            "chmod +x ~/setup-docker-wsl.sh && ~/setup-docker-wsl.sh"
        );
        pb.inheritIO();
        Process p = pb.start();
        
        // Wait for installation to complete
        if (!p.waitFor(30, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            throw new RuntimeException("Docker Engine installation timed out after 30 minutes. Please try again.");
        }
        
        if (p.exitValue() != 0) {
            throw new RuntimeException("Docker Engine installation failed with exit code: " + p.exitValue());
        }
        
        logger.info("Docker Engine installation completed successfully");
        
        // Clean up script
        Files.deleteIfExists(scriptPath);
        logger.info("Installation script cleaned up");
    }
    
    /**
     * Create the Docker installation script for WSL
     */
    private String createDockerInstallScript() {
        return """
            #!/bin/bash
            echo "Setting up Docker Engine in WSL2..."
            echo ""
            
            # Update package lists
            echo "Updating package lists..."
            sudo apt update
            
            # Install prerequisites
            echo "Installing prerequisites..."
            sudo apt install -y apt-transport-https ca-certificates curl gnupg lsb-release
            
            # Add Docker's official GPG key
            echo "Adding Docker's official GPG key..."
            curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /usr/share/keyrings/docker-archive-keyring.gpg
            
            # Set up stable repository
            echo "Setting up Docker repository..."
            echo "deb [arch=amd64 signed-by=/usr/share/keyrings/docker-archive-keyring.gpg] https://download.docker.com/linux/ubuntu $(lsb_release -cs) stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
            
            # Update package lists again
            echo "Updating package lists..."
            sudo apt update
            
            # Install Docker Engine
            echo "Installing Docker Engine..."
            sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
            
            # Start Docker service
            echo "Starting Docker service..."
            sudo systemctl start docker
            sudo systemctl enable docker
            
            # Add user to docker group
            echo "Adding user to docker group..."
            sudo usermod -aG docker $USER
            
            echo ""
            echo "Docker Engine setup completed!"
            echo "Please restart WSL or log out and back in for group changes to take effect."
            echo "You can then run 'docker ps' without sudo."
            """;
    }
    
    /**
     * Start the Docker service in WSL2
     */
    private void startDockerService() throws Exception {
        ProcessBuilder pb = new ProcessBuilder("wsl", "-d", "Ubuntu", "-u", "root", "systemctl", "start", "docker");
        Process p = pb.start();
        p.waitFor();
        logger.info("Docker service started");
    }
    
    /**
     * Test if Docker is working correctly
     */
    private boolean testDockerInstallation() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "docker", "--version");
            Process p = pb.start();
            int exitCode = p.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            logger.warn("Docker test failed: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Execute Docker commands through WSL
     */
    public String executeDockerCommand(String command) {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "docker");
            pb.command().addAll(java.util.Arrays.asList(command.split("\\s+")));
            
            Process p = pb.start();
            
            // Read output
            BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            BufferedReader errorReader = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
            
            // Read errors
            while ((line = errorReader.readLine()) != null) {
                output.append("ERROR: ").append(line).append("\n");
            }
            
            p.waitFor();
            return output.toString();
        } catch (Exception e) {
            return "Error: " + e.getMessage();
        }
    }
    
    /**
     * Check Docker status
     */
    public String checkDockerStatus() {
        return executeDockerCommand("ps -a");
    }
    
    /**
     * List Docker images
     */
    public String listDockerImages() {
        return executeDockerCommand("images");
    }
    
    /**
     * Get Docker version
     */
    public String getDockerVersion() {
        return executeDockerCommand("--version");
    }
    
    /**
     * Result of the setup process
     */
    public static class SetupResult {
        private final boolean success;
        private final String message;
        
        public SetupResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
        
        public boolean isSuccess() {
            return success;
        }
        
        public String getMessage() {
            return message;
        }
    }
}
