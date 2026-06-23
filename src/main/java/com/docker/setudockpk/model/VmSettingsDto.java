package com.docker.setudockpk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class VmSettingsDto {
    
    @JsonProperty("memory")
    private int memory;
    
    @JsonProperty("cpuCores")
    private int cpuCores;
    
    @JsonProperty("dataDirectory")
    private String dataDirectory;
    
    @JsonProperty("diskLimit")
    private int diskLimit;
    
    @JsonProperty("exposeDockerPort")
    private boolean exposeDockerPort;
    
    @JsonProperty("useProxy")
    private boolean useProxy;
    
    @JsonProperty("proxyUrl")
    private String proxyUrl;
    
    @JsonProperty("enableExperimental")
    private boolean enableExperimental;
    
    @JsonProperty("enableBuildKit")
    private boolean enableBuildKit;
    
    @JsonProperty("autoStart")
    private boolean autoStart;
    
    @JsonProperty("wslDistroName")
    private String wslDistroName;
    
    // Constructors
    public VmSettingsDto() {}
    
    public VmSettingsDto(int memory, int cpuCores, String dataDirectory, int diskLimit,
                        boolean exposeDockerPort, boolean useProxy, String proxyUrl,
                        boolean enableExperimental, boolean enableBuildKit, 
                        boolean autoStart, String wslDistroName) {
        this.memory = memory;
        this.cpuCores = cpuCores;
        this.dataDirectory = dataDirectory;
        this.diskLimit = diskLimit;
        this.exposeDockerPort = exposeDockerPort;
        this.useProxy = useProxy;
        this.proxyUrl = proxyUrl;
        this.enableExperimental = enableExperimental;
        this.enableBuildKit = enableBuildKit;
        this.autoStart = autoStart;
        this.wslDistroName = wslDistroName;
    }
    
    // Getters and Setters
    public int getMemory() {
        return memory;
    }
    
    public void setMemory(int memory) {
        this.memory = memory;
    }
    
    public int getCpuCores() {
        return cpuCores;
    }
    
    public void setCpuCores(int cpuCores) {
        this.cpuCores = cpuCores;
    }
    
    public String getDataDirectory() {
        return dataDirectory;
    }
    
    public void setDataDirectory(String dataDirectory) {
        this.dataDirectory = dataDirectory;
    }
    
    public int getDiskLimit() {
        return diskLimit;
    }
    
    public void setDiskLimit(int diskLimit) {
        this.diskLimit = diskLimit;
    }
    
    public boolean isExposeDockerPort() {
        return exposeDockerPort;
    }
    
    public void setExposeDockerPort(boolean exposeDockerPort) {
        this.exposeDockerPort = exposeDockerPort;
    }
    
    public boolean isUseProxy() {
        return useProxy;
    }
    
    public void setUseProxy(boolean useProxy) {
        this.useProxy = useProxy;
    }
    
    public String getProxyUrl() {
        return proxyUrl;
    }
    
    public void setProxyUrl(String proxyUrl) {
        this.proxyUrl = proxyUrl;
    }
    
    public boolean isEnableExperimental() {
        return enableExperimental;
    }
    
    public void setEnableExperimental(boolean enableExperimental) {
        this.enableExperimental = enableExperimental;
    }
    
    public boolean isEnableBuildKit() {
        return enableBuildKit;
    }
    
    public void setEnableBuildKit(boolean enableBuildKit) {
        this.enableBuildKit = enableBuildKit;
    }
    
    public boolean isAutoStart() {
        return autoStart;
    }
    
    public void setAutoStart(boolean autoStart) {
        this.autoStart = autoStart;
    }
    
    public String getWslDistroName() {
        return wslDistroName;
    }
    
    public void setWslDistroName(String wslDistroName) {
        this.wslDistroName = wslDistroName;
    }
    
    @Override
    public String toString() {
        return "VmSettingsDto{" +
                "memory=" + memory +
                ", cpuCores=" + cpuCores +
                ", dataDirectory='" + dataDirectory + '\'' +
                ", diskLimit=" + diskLimit +
                ", exposeDockerPort=" + exposeDockerPort +
                ", useProxy=" + useProxy +
                ", proxyUrl='" + proxyUrl + '\'' +
                ", enableExperimental=" + enableExperimental +
                ", enableBuildKit=" + enableBuildKit +
                ", autoStart=" + autoStart +
                ", wslDistroName='" + wslDistroName + '\'' +
                '}';
    }
}
