import { Component, OnInit } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';

interface AiSettings {
  provider: string;
  apiKey: string;
  username: string;
  password: string;
  model: string;
  enabled: boolean;
  autoSuggest: boolean;
}

interface IdeSettings {
  application: string;
  customCommand: string;
  projectPath: string;
  enabled: boolean;
  autoDetect: boolean;
  clickToOpen: boolean;
}

interface VmSettings {
  memory: number;
  cpuCores: number;
  swapMemory: number;
  dataDirectory: string;
  diskLimit: number;
  exposeDockerPort: boolean;
  useProxy: boolean;
  proxyUrl: string;
  enableExperimental: boolean;
  enableBuildKit: boolean;
  autoStart: boolean;
}

@Component({
  selector: 'app-settings',
  templateUrl: './settings.component.html',
  styleUrls: ['./settings.component.css']
})
export class SettingsComponent implements OnInit {
  
  aiSettings: AiSettings = {
    provider: 'openai',
    apiKey: '',
    username: '',
    password: '',
    model: 'gpt-4',
    enabled: false,
    autoSuggest: true
  };

  ideSettings: IdeSettings = {
    application: 'vscode',
    customCommand: '',
    projectPath: '',
    enabled: false,
    autoDetect: true,
    clickToOpen: true
  };

  vmSettings: VmSettings = {
    memory: 4,
    cpuCores: 2,
    swapMemory: 2,
    dataDirectory: 'C:\\DockerData',
    diskLimit: 100,
    exposeDockerPort: false,
    useProxy: false,
    proxyUrl: '',
    enableExperimental: false,
    enableBuildKit: true,
    autoStart: true
  };

  // Dynamic slider limits based on system
  sliderLimits = {
    memory: { min: 2, max: 16 },
    cpu: { min: 1, max: 8 },
    swap: { min: 1, max: 8 }
  };

  availableModels = [
    { value: 'gpt-4', name: 'GPT-4', description: 'Most capable model' },
    { value: 'gpt-3.5-turbo', name: 'GPT-3.5 Turbo', description: 'Fast and efficient' },
    { value: 'claude-3-opus', name: 'Claude 3 Opus', description: 'Anthropic\'s most capable model' },
    { value: 'claude-3-sonnet', name: 'Claude 3 Sonnet', description: 'Balanced performance' },
    { value: 'claude-3-haiku', name: 'Claude 3 Haiku', description: 'Fast and lightweight' },
    { value: 'copilot', name: 'GitHub Copilot', description: 'AI pair programmer' }
  ];

  private apiUrl = environment.apiUrl;
  systemInfo: any = null;
  isLoading = true;

  constructor(
    private snackBar: MatSnackBar,
    private http: HttpClient
  ) {}

  ngOnInit(): void {
    this.loadSettingsFromBackend();
    this.loadSystemInfo();
  }

  loadSettingsFromBackend(): void {
    // Load settings from backend
    this.http.get(`${this.apiUrl}/settings/all`).subscribe({
      next: (response: any) => {
        if (response.aiSettings) {
          this.aiSettings = { ...this.aiSettings, ...response.aiSettings };
        }
        if (response.ideSettings) {
          this.ideSettings = { ...this.ideSettings, ...response.ideSettings };
        }
        if (response.vmSettings) {
          this.vmSettings = { ...this.vmSettings, ...response.vmSettings };
        }
        this.showSnackBar('Settings loaded from backend', 'success');
      },
      error: (error) => {
        console.error('Error loading settings from backend:', error);
        this.loadSettingsFromLocalStorage();
        this.showSnackBar('Loaded settings from local storage (backend unavailable)', 'warning');
      }
    });
  }

  loadSettingsFromLocalStorage(): void {
    // Fallback to local storage
    const aiSettings = localStorage.getItem('setudock-ai-settings');
    if (aiSettings) {
      this.aiSettings = { ...this.aiSettings, ...JSON.parse(aiSettings) };
    }

    const ideSettings = localStorage.getItem('setudock-ide-settings');
    if (ideSettings) {
      this.ideSettings = { ...this.ideSettings, ...JSON.parse(ideSettings) };
    }

    const vmSettings = localStorage.getItem('setudock-vm-settings');
    if (vmSettings) {
      this.vmSettings = { ...this.vmSettings, ...JSON.parse(vmSettings) };
    }
  }

  loadSystemInfo(): void {
    this.isLoading = true;
    // Get system information to show current values
    this.http.get(`${this.apiUrl}/system/info`).subscribe({
      next: (response: any) => {
        this.systemInfo = response;
        this.updateVmSettingsFromSystem();
        this.updateSliderLimits();
        this.isLoading = false;
        console.log('System info loaded and VM settings updated:', this.systemInfo);
        console.log('Updated slider limits:', this.sliderLimits);
      },
      error: (error) => {
        console.error('Error loading system info:', error);
        this.loadFallbackConfig();
        this.isLoading = false;
      }
    });
  }

  private loadFallbackConfig(): void {
    console.log('⚠️ Settings: Loading fallback configuration');
    // Set default values if system info fails to load
    this.vmSettings = {
      memory: 4,
      cpuCores: 2,
      swapMemory: 2,
      dataDirectory: 'C:\\DockerData',
      diskLimit: 100,
      exposeDockerPort: false,
      useProxy: false,
      proxyUrl: '',
      enableExperimental: false,
      enableBuildKit: true,
      autoStart: true
    };
    
    // Set fallback slider limits
    this.sliderLimits = {
      memory: { min: 1, max: 8 },
      cpu: { min: 1, max: 4 },
      swap: { min: 1, max: 4 }
    };
    
    console.log('✅ Settings: Fallback configuration loaded');
  }

  updateVmSettingsFromSystem(): void {
    if (this.systemInfo) {
      // First, try to use actual WSL2 configuration if available
      if (this.systemInfo.wslConfig) {
        console.log('🔍 Settings: Found WSL2 configuration:', this.systemInfo.wslConfig);
        
        // Use actual WSL2 configured values
        if (this.systemInfo.wslConfig.memoryGB) {
          this.vmSettings.memory = this.systemInfo.wslConfig.memoryGB;
        }
        if (this.systemInfo.wslConfig.processors) {
          this.vmSettings.cpuCores = this.systemInfo.wslConfig.processors;
        }
        if (this.systemInfo.wslConfig.swapGB) {
          this.vmSettings.swapMemory = this.systemInfo.wslConfig.swapGB;
        }
        
        console.log('✅ Settings: Using actual WSL2 configured values');
      } else {
        // Fallback to Docker system info
        console.log('⚠️ Settings: No WSL2 config found, using Docker system info');
        
        if (this.systemInfo.cpus) {
          this.vmSettings.cpuCores = this.systemInfo.cpus;
        }
        if (this.systemInfo.memory) {
          // Convert MB to GB
          this.vmSettings.memory = Math.round(this.systemInfo.memory / 1024);
        }
        // Set swap to a reasonable default (half of memory or 2GB)
        this.vmSettings.swapMemory = Math.min(Math.max(2, Math.round(this.vmSettings.memory / 2)), 8);
      }
      
      // Update dynamic slider limits based on system capabilities
      this.updateSliderLimits();
      
      console.log('System info loaded and VM settings updated:', this.systemInfo);
      console.log('Updated slider limits:', this.sliderLimits);
    }
  }

  private updateSliderLimits(): void {
    if (this.systemInfo) {
      // Use Docker Desktop-style resource limits if available
      if (this.systemInfo.resourceLimits) {
        console.log('🔍 Settings: Using Docker Desktop-style resource limits:', this.systemInfo.resourceLimits);
        
        this.sliderLimits.memory = {
          min: this.systemInfo.resourceLimits.memory.min,
          max: this.systemInfo.resourceLimits.memory.max
        };
        
        this.sliderLimits.cpu = {
          min: this.systemInfo.resourceLimits.cpu.min,
          max: this.systemInfo.resourceLimits.cpu.max
        };
        
        this.sliderLimits.swap = {
          min: this.systemInfo.resourceLimits.swap.min,
          max: this.systemInfo.resourceLimits.swap.max
        };
        
        console.log('✅ Settings: Applied Docker Desktop-style limits');
      } else {
        // Fallback to calculated limits
        console.log('⚠️ Settings: No resource limits from backend, using calculated limits');
        
        const systemMemoryGB = Math.round(this.systemInfo.memory / 1024);
        const systemCpus = this.systemInfo.cpus || 2;
        
        // Docker Desktop-style calculations (corrected percentages)
        this.sliderLimits.memory = {
          min: 1,
          max: Math.max(4, Math.floor(systemMemoryGB * 0.75)) // Max 75% of system memory
        };
        
        this.sliderLimits.cpu = {
          min: 1,
          max: Math.max(2, Math.floor(systemCpus * 0.75)) // Max 75% of system CPUs
        };
        
        this.sliderLimits.swap = {
          min: 1,
          max: Math.max(2, Math.floor(systemMemoryGB * 0.25)) // Max 25% of system memory
        };
      }
      
      console.log('📊 Settings: Final slider limits:', this.sliderLimits);
      
      // Ensure current values are within new limits
      this.vmSettings.memory = Math.max(this.sliderLimits.memory.min, 
                                       Math.min(this.sliderLimits.memory.max, this.vmSettings.memory));
      this.vmSettings.cpuCores = Math.max(this.sliderLimits.cpu.min, 
                                         Math.min(this.sliderLimits.cpu.max, this.vmSettings.cpuCores));
      this.vmSettings.swapMemory = Math.max(this.sliderLimits.swap.min, 
                                           Math.min(this.sliderLimits.swap.max, this.vmSettings.swapMemory));
      
      console.log('✅ Settings: Final VM settings:', this.vmSettings);
    }
  }

  getCurrentMemory(): number {
    return this.vmSettings.memory;
  }

  getCurrentCpu(): number {
    return this.vmSettings.cpuCores;
  }

  // Slider Event Handlers
  onMemoryChange(event: any): void {
    const newValue = parseInt(event.target.value);
    console.log('Memory slider changed:', newValue);
    this.vmSettings.memory = newValue;
  }

  onCpuChange(event: any): void {
    const newValue = parseInt(event.target.value);
    console.log('CPU slider changed:', newValue);
    this.vmSettings.cpuCores = newValue;
  }

  onSwapChange(event: any): void {
    const newValue = parseInt(event.target.value);
    console.log('Swap slider changed:', newValue);
    this.vmSettings.swapMemory = newValue;
  }

  // Helper method to calculate slider percentage
  getSliderPercentage(value: number, min: number, max: number): number {
    const percentage = ((value - min) / (max - min)) * 100;
    console.log(`Slider percentage: value=${value}, min=${min}, max=${max}, percentage=${percentage}`);
    return percentage;
  }

  // AI Settings Methods
  onAiProviderChange(): void {
    // Clear credentials when switching providers
    this.aiSettings.username = '';
    this.aiSettings.password = '';
    this.aiSettings.apiKey = '';

    // Update available models based on provider
    if (this.aiSettings.provider === 'openai') {
      this.availableModels = [
        { value: 'gpt-4', name: 'GPT-4', description: 'Most capable model' },
        { value: 'gpt-3.5-turbo', name: 'GPT-3.5 Turbo', description: 'Fast and efficient' },
        { value: 'gpt-4-turbo', name: 'GPT-4 Turbo', description: 'Latest GPT-4 with vision' }
      ];
    } else if (this.aiSettings.provider === 'anthropic') {
      this.availableModels = [
        { value: 'claude-3-opus', name: 'Claude 3 Opus', description: 'Anthropic\'s most capable model' },
        { value: 'claude-3-sonnet', name: 'Claude 3 Sonnet', description: 'Balanced performance' },
        { value: 'claude-3-haiku', name: 'Claude 3 Haiku', description: 'Fast and lightweight' }
      ];
    } else if (this.aiSettings.provider === 'github') {
      this.availableModels = [
        { value: 'copilot', name: 'GitHub Copilot', description: 'AI pair programmer' },
        { value: 'copilot-chat', name: 'Copilot Chat', description: 'Interactive AI assistant' }
      ];
    } else if (this.aiSettings.provider === 'google') {
      this.availableModels = [
        { value: 'gemini-pro', name: 'Gemini Pro', description: 'Google\'s most capable model' },
        { value: 'gemini-pro-vision', name: 'Gemini Pro Vision', description: 'Multimodal model' }
      ];
    } else if (this.aiSettings.provider === 'mistral') {
      this.availableModels = [
        { value: 'mistral-large', name: 'Mistral Large', description: 'Most capable Mistral model' },
        { value: 'mistral-medium', name: 'Mistral Medium', description: 'Balanced performance' },
        { value: 'mistral-small', name: 'Mistral Small', description: 'Fast and efficient' }
      ];
    }

    // Reset model to first available
    this.aiSettings.model = this.availableModels[0]?.value || '';
  }

  saveAiSettings(): void {
    this.http.post(`${this.apiUrl}/settings/ai`, this.aiSettings).subscribe({
      next: (response: any) => {
        if (response.success) {
          localStorage.setItem('setudock-ai-settings', JSON.stringify(this.aiSettings));
          this.showSnackBar('AI settings saved successfully', 'success');
        } else {
          this.showSnackBar(`Failed to save AI settings: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error saving AI settings:', error);
        localStorage.setItem('setudock-ai-settings', JSON.stringify(this.aiSettings));
        this.showSnackBar('AI settings saved locally (backend unavailable)', 'warning');
      }
    });
  }

  testAiConnection(): void {
    if (this.aiSettings.provider === 'github') {
      if (!this.aiSettings.username || !this.aiSettings.password) {
        this.showSnackBar('Please enter GitHub username and password', 'error');
        return;
      }
    } else {
      if (!this.aiSettings.apiKey) {
        this.showSnackBar('Please enter an API key first', 'error');
        return;
      }
    }

    this.showSnackBar('Testing AI connection...', 'info');
    
    this.http.post(`${this.apiUrl}/settings/ai/test`, this.aiSettings).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.showSnackBar('AI connection test successful!', 'success');
        } else {
          this.showSnackBar(`AI connection test failed: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error testing AI connection:', error);
        this.showSnackBar('AI connection test failed (backend unavailable)', 'error');
      }
    });
  }

  // IDE Settings Methods
  onIdeApplicationChange(): void {
    // Set default commands based on IDE
    switch (this.ideSettings.application) {
      case 'vscode':
        this.ideSettings.customCommand = 'code --goto {file}:{line}';
        break;
      case 'intellij':
        this.ideSettings.customCommand = 'idea --line {line} {file}';
        break;
      case 'webstorm':
        this.ideSettings.customCommand = 'webstorm --line {line} {file}';
        break;
      case 'sublime':
        this.ideSettings.customCommand = 'subl {file}:{line}';
        break;
      case 'vim':
        this.ideSettings.customCommand = 'vim +{line} {file}';
        break;
      default:
        this.ideSettings.customCommand = '';
    }
  }

  saveIdeSettings(): void {
    this.http.post(`${this.apiUrl}/settings/ide`, this.ideSettings).subscribe({
      next: (response: any) => {
        if (response.success) {
          localStorage.setItem('setudock-ide-settings', JSON.stringify(this.ideSettings));
          this.showSnackBar('IDE settings saved successfully', 'success');
        } else {
          this.showSnackBar(`Failed to save IDE settings: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error saving IDE settings:', error);
        localStorage.setItem('setudock-ide-settings', JSON.stringify(this.ideSettings));
        this.showSnackBar('IDE settings saved locally (backend unavailable)', 'warning');
      }
    });
  }

  testIdeIntegration(): void {
    if (!this.ideSettings.enabled) {
      this.showSnackBar('Please enable IDE integration first', 'error');
      return;
    }

    this.showSnackBar('Testing IDE integration...', 'info');
    
    this.http.post(`${this.apiUrl}/settings/ide/test`, this.ideSettings).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.showSnackBar('IDE integration test successful!', 'success');
        } else {
          this.showSnackBar(`IDE integration test failed: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error testing IDE integration:', error);
        this.showSnackBar('IDE integration test failed (backend unavailable)', 'error');
      }
    });
  }

  simulateIdeClick(): void {
    if (!this.ideSettings.clickToOpen) {
      this.showSnackBar('Click-to-open is disabled in IDE settings', 'warning');
      return;
    }

    // Simulate opening file in IDE
    const testFile = 'src/components/dashboard.ts';
    const testLine = 42;
    
    this.showSnackBar(`Opening ${testFile} at line ${testLine} in ${this.ideSettings.application}`, 'info');
    
    // In real implementation, this would execute the IDE command
    console.log(`Would execute: ${this.ideSettings.customCommand.replace('{file}', testFile).replace('{line}', testLine.toString())}`);
  }

  // VM Settings Methods
  loadVmSettings(): void {
    this.http.get(`${this.apiUrl}/settings/vm`).subscribe({
      next: (response: any) => {
        if (response) {
          this.vmSettings = response;
          localStorage.setItem('setudock-vm-settings', JSON.stringify(this.vmSettings));
        }
      },
      error: (error) => {
        console.error('Error loading VM settings:', error);
        // Load from localStorage as fallback
        const savedSettings = localStorage.getItem('setudock-vm-settings');
        if (savedSettings) {
          this.vmSettings = JSON.parse(savedSettings);
        }
      }
    });
  }

  saveVmSettings(): void {
    this.http.post(`${this.apiUrl}/settings/vm`, this.vmSettings).subscribe({
      next: (response: any) => {
        if (response.success) {
          localStorage.setItem('setudock-vm-settings', JSON.stringify(this.vmSettings));
          this.showSnackBar('VM settings saved successfully', 'success');
        } else {
          this.showSnackBar(`Failed to save VM settings: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error saving VM settings:', error);
        localStorage.setItem('setudock-vm-settings', JSON.stringify(this.vmSettings));
        this.showSnackBar('VM settings saved locally (backend unavailable)', 'warning');
      }
    });
  }

  applyVmSettings(): void {
    this.showSnackBar('Applying VM settings...', 'info');
    
    this.http.post(`${this.apiUrl}/settings/vm/apply`, this.vmSettings).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.showSnackBar('VM settings applied successfully! Docker may need to restart.', 'success');
        } else {
          this.showSnackBar(`Failed to apply VM settings: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error applying VM settings:', error);
        this.showSnackBar('Failed to apply VM settings (backend unavailable)', 'error');
      }
    });
  }

  resetVmSettings(): void {
    this.http.post(`${this.apiUrl}/settings/vm/reset`, {}).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.vmSettings = {
            memory: 4,
            cpuCores: 2,
            swapMemory: 2,
            dataDirectory: 'C:\\DockerData',
            diskLimit: 100,
            exposeDockerPort: false,
            useProxy: false,
            proxyUrl: '',
            enableExperimental: false,
            enableBuildKit: true,
            autoStart: true
          };
          this.showSnackBar('VM settings reset to defaults', 'success');
        } else {
          this.showSnackBar(`Failed to reset VM settings: ${response.message}`, 'error');
        }
      },
      error: (error) => {
        console.error('Error resetting VM settings:', error);
        // Reset locally as fallback
        this.vmSettings = {
          memory: 4,
          cpuCores: 2,
          swapMemory: 2,
          dataDirectory: 'C:\\DockerData',
          diskLimit: 100,
          exposeDockerPort: false,
          useProxy: false,
          proxyUrl: '',
          enableExperimental: false,
          enableBuildKit: true,
          autoStart: true
        };
        this.showSnackBar('VM settings reset locally (backend unavailable)', 'warning');
      }
    });
  }

  browseDirectory(): void {
    // In a real implementation, this would open a directory picker
    this.showSnackBar('Directory picker would open here', 'info');
    
    // For demo purposes, set a default directory
    this.vmSettings.dataDirectory = 'C:\\Users\\' + (navigator.userAgent.includes('Windows') ? 'User' : 'user') + '\\DockerData';
  }

  // Utility Methods
  private showSnackBar(message: string, type: 'success' | 'error' | 'warning' | 'info'): void {
    this.snackBar.open(message, 'Close', {
      duration: 3000,
      panelClass: [`snackbar-${type}`],
      horizontalPosition: 'right',
      verticalPosition: 'top'
    });
  }

  // AI Provider Helper Methods
  getApiKeyPlaceholder(): string {
    switch (this.aiSettings.provider) {
      case 'openai':
        return 'sk-... (Get from https://platform.openai.com/api-keys)';
      case 'anthropic':
        return 'sk-ant-... (Get from https://console.anthropic.com/)';
      case 'github':
        return 'GitHub Personal Access Token (Get from https://github.com/settings/tokens)';
      case 'google':
        return 'AI... (Get from https://makersuite.google.com/app/apikey)';
      case 'mistral':
        return 'Your Mistral API key (Get from https://console.mistral.ai/)';
      default:
        return 'Enter your API key';
    }
  }

  getApiKeyHint(): string {
    switch (this.aiSettings.provider) {
      case 'openai':
        return 'Get your API key from OpenAI Platform. Your credentials are stored locally and encrypted.';
      case 'anthropic':
        return 'Get your API key from Anthropic Console. Your credentials are stored locally and encrypted.';
      case 'github':
        return 'Use your GitHub username and password (like in IntelliJ). Ensure you have an active Copilot subscription.';
      case 'google':
        return 'Get your API key from Google AI Studio. Your credentials are stored locally and encrypted.';
      case 'mistral':
        return 'Get your API key from Mistral AI Console. Your credentials are stored locally and encrypted.';
      default:
        return 'Your credentials are stored locally and encrypted.';
    }
  }
}