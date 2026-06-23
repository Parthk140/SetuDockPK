package com.docker.setudockpk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AllSettingsDto {
    
    @JsonProperty("aiSettings")
    private AiSettingsDto aiSettings;
    
    @JsonProperty("ideSettings")
    private IdeSettingsDto ideSettings;
    
    @JsonProperty("vmSettings")
    private VmSettingsDto vmSettings;
    
    // Constructors
    public AllSettingsDto() {}
    
    public AllSettingsDto(AiSettingsDto aiSettings, IdeSettingsDto ideSettings, VmSettingsDto vmSettings) {
        this.aiSettings = aiSettings;
        this.ideSettings = ideSettings;
        this.vmSettings = vmSettings;
    }
    
    // Getters and Setters
    public AiSettingsDto getAiSettings() {
        return aiSettings;
    }
    
    public void setAiSettings(AiSettingsDto aiSettings) {
        this.aiSettings = aiSettings;
    }
    
    public IdeSettingsDto getIdeSettings() {
        return ideSettings;
    }
    
    public void setIdeSettings(IdeSettingsDto ideSettings) {
        this.ideSettings = ideSettings;
    }
    
    public VmSettingsDto getVmSettings() {
        return vmSettings;
    }
    
    public void setVmSettings(VmSettingsDto vmSettings) {
        this.vmSettings = vmSettings;
    }
    
    @Override
    public String toString() {
        return "AllSettingsDto{" +
                "aiSettings=" + aiSettings +
                ", ideSettings=" + ideSettings +
                ", vmSettings=" + vmSettings +
                '}';
    }
}
