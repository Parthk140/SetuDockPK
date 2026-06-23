package com.docker.setudockpk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class IdeSettingsDto {
    
    @JsonProperty("application")
    private String application;
    
    @JsonProperty("customCommand")
    private String customCommand;
    
    @JsonProperty("projectPath")
    private String projectPath;
    
    @JsonProperty("enabled")
    private boolean enabled;
    
    @JsonProperty("autoDetect")
    private boolean autoDetect;
    
    @JsonProperty("clickToOpen")
    private boolean clickToOpen;
    
    // Constructors
    public IdeSettingsDto() {}
    
    public IdeSettingsDto(String application, String customCommand, String projectPath, 
                         boolean enabled, boolean autoDetect, boolean clickToOpen) {
        this.application = application;
        this.customCommand = customCommand;
        this.projectPath = projectPath;
        this.enabled = enabled;
        this.autoDetect = autoDetect;
        this.clickToOpen = clickToOpen;
    }
    
    // Getters and Setters
    public String getApplication() {
        return application;
    }
    
    public void setApplication(String application) {
        this.application = application;
    }
    
    public String getCustomCommand() {
        return customCommand;
    }
    
    public void setCustomCommand(String customCommand) {
        this.customCommand = customCommand;
    }
    
    public String getProjectPath() {
        return projectPath;
    }
    
    public void setProjectPath(String projectPath) {
        this.projectPath = projectPath;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    public boolean isAutoDetect() {
        return autoDetect;
    }
    
    public void setAutoDetect(boolean autoDetect) {
        this.autoDetect = autoDetect;
    }
    
    public boolean isClickToOpen() {
        return clickToOpen;
    }
    
    public void setClickToOpen(boolean clickToOpen) {
        this.clickToOpen = clickToOpen;
    }
    
    @Override
    public String toString() {
        return "IdeSettingsDto{" +
                "application='" + application + '\'' +
                ", customCommand='" + customCommand + '\'' +
                ", projectPath='" + projectPath + '\'' +
                ", enabled=" + enabled +
                ", autoDetect=" + autoDetect +
                ", clickToOpen=" + clickToOpen +
                '}';
    }
}
