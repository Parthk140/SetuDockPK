package com.docker.setudockpk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AiSettingsDto {
    
    @JsonProperty("provider")
    private String provider;
    
    @JsonProperty("apiKey")
    private String apiKey;
    
    @JsonProperty("username")
    private String username;
    
    @JsonProperty("password")
    private String password;
    
    @JsonProperty("model")
    private String model;
    
    @JsonProperty("enabled")
    private boolean enabled;
    
    @JsonProperty("autoSuggest")
    private boolean autoSuggest;
    
    // Constructors
    public AiSettingsDto() {}
    
    public AiSettingsDto(String provider, String apiKey, String username, String password, String model, boolean enabled, boolean autoSuggest) {
        this.provider = provider;
        this.apiKey = apiKey;
        this.username = username;
        this.password = password;
        this.model = model;
        this.enabled = enabled;
        this.autoSuggest = autoSuggest;
    }
    
    // Getters and Setters
    public String getProvider() {
        return provider;
    }
    
    public void setProvider(String provider) {
        this.provider = provider;
    }
    
    public String getApiKey() {
        return apiKey;
    }
    
    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }
    
    public String getModel() {
        return model;
    }
    
    public void setModel(String model) {
        this.model = model;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    public boolean isAutoSuggest() {
        return autoSuggest;
    }
    
    public void setAutoSuggest(boolean autoSuggest) {
        this.autoSuggest = autoSuggest;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
    }
    
    public String getPassword() {
        return password;
    }
    
    public void setPassword(String password) {
        this.password = password;
    }
    
    @Override
    public String toString() {
        return "AiSettingsDto{" +
                "provider='" + provider + '\'' +
                ", apiKey='" + (apiKey != null ? "[HIDDEN]" : "null") + '\'' +
                ", username='" + (username != null ? "[HIDDEN]" : "null") + '\'' +
                ", password='" + (password != null ? "[HIDDEN]" : "null") + '\'' +
                ", model='" + model + '\'' +
                ", enabled=" + enabled +
                ", autoSuggest=" + autoSuggest +
                '}';
    }
}
