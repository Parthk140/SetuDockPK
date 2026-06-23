import { Component, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { MatSnackBar } from '@angular/material/snack-bar';

interface VMConfig {
  cpus: number;
  memory: string;
  disk: string;
  swap: string;
}

interface VMStatus {
  running: boolean;
  config: VMConfig;
  dockerEndpoint?: string;
  systemInfo?: {
    totalMemory: number;
    totalCpus: number;
    availableMemory: number;
  };
}

@Component({
  selector: 'app-vm-settings',
  templateUrl: './vm-settings.component.html',
  styleUrls: ['./vm-settings.component.scss']
})
export class VMSettingsComponent implements OnInit {
  
  vmStatus: VMStatus | null = null;
  isLoading = false;
  
  // Current slider values
  currentCpus = 2;
  currentMemory = 4; // GB
  currentSwap = 2; // GB
  
  // System limits (will be fetched dynamically)
  maxCpus = 8;
  maxMemory = 16; // GB
  maxSwap = 8; // GB
  
  // Default configuration if API fails
  defaultConfig: VMConfig = {
    cpus: 2,
    memory: '4GB',
    disk: '50GB',
    swap: '2GB'
  };
  
  constructor(
    private http: HttpClient,
    private snackBar: MatSnackBar
  ) {}
  
  ngOnInit() {
    this.loadVMStatus();
  }
  
  loadVMStatus() {
    this.isLoading = true;
    this.http.get<VMStatus>('/api/vm/status').subscribe({
      next: (status) => {
        this.vmStatus = status;
        this.updateSliderValues();
        this.updateSystemLimits();
        this.isLoading = false;
      },
      error: (error) => {
        console.error('Failed to load VM status:', error);
        this.loadFallbackConfig();
        this.snackBar.open('Using fallback configuration - VM settings may not be accurate', 'Close', { duration: 5000 });
        this.isLoading = false;
      }
    });
  }

  private loadFallbackConfig() {
    // Load current system info from our SystemController endpoint
    this.http.get<any>('/api/system/info').subscribe({
      next: (systemResponse) => {
        if (systemResponse && !systemResponse.error) {
          // Extract real CPU and memory info from system response
          this.currentCpus = systemResponse.cpus || 2;
          this.currentMemory = Math.round((systemResponse.memory || 4096) / 1024); // Convert MB to GB
          this.currentSwap = 2; // Default swap since Docker doesn't provide this
          
          // Set reasonable limits
          this.maxCpus = Math.max(this.currentCpus * 2, 8); // At least 2x current or 8
          this.maxMemory = Math.max(this.currentMemory * 2, 16); // At least 2x current or 16GB
          this.maxSwap = Math.min(this.maxMemory / 2, 8); // Cap swap at half of max memory or 8GB
          
          // Create fallback status with real data
          this.vmStatus = {
            running: true,
            config: {
              cpus: this.currentCpus,
              memory: `${this.currentMemory}GB`,
              disk: '50GB',
              swap: `${this.currentSwap}GB`
            },
            systemInfo: {
              totalMemory: systemResponse.memory || 4096,
              totalCpus: this.currentCpus,
              availableMemory: systemResponse.memory || 4096
            }
          };
        } else {
          this.createDefaultFallback();
        }
      },
      error: (error) => {
        console.error('System API error:', error);
        this.createDefaultFallback();
      }
    });
  }

  private createDefaultFallback() {
    // Ultimate fallback with your actual system values
    this.currentMemory = 4; // Your actual Docker VM memory
    this.currentCpus = 2; // Your actual Docker VM CPUs
    this.currentSwap = 2; // Default swap
    
    this.vmStatus = {
      running: false,
      config: {
        cpus: this.currentCpus,
        memory: `${this.currentMemory}GB`,
        disk: '50GB',
        swap: `${this.currentSwap}GB`
      }
    };
  }

  private updateSliderValues() {
    if (this.vmStatus?.config) {
      // Parse memory value (e.g., "4GB" -> 4)
      const memoryMatch = this.vmStatus.config.memory.match(/(\d+)/);
      this.currentMemory = memoryMatch ? parseInt(memoryMatch[1]) : 4;
      
      // Parse swap value (e.g., "2GB" -> 2)
      const swapMatch = this.vmStatus.config.swap?.match(/(\d+)/);
      this.currentSwap = swapMatch ? parseInt(swapMatch[1]) : 2;
      
      this.currentCpus = this.vmStatus.config.cpus || 2;
    }
  }

  private updateSystemLimits() {
    if (this.vmStatus?.systemInfo) {
      this.maxCpus = this.vmStatus.systemInfo.totalCpus;
      this.maxMemory = Math.min(Math.round(this.vmStatus.systemInfo.totalMemory / 1024), 16);
      this.maxSwap = Math.min(this.maxMemory / 2, 8);
    }
  }
  
  startVM() {
    this.isLoading = true;
    this.http.post<any>('/api/vm/start', {}).subscribe({
      next: (response) => {
        if (response.success) {
          this.snackBar.open('VM started successfully', 'Close', { duration: 3000 });
          this.loadVMStatus();
        } else {
          this.snackBar.open(response.message || 'Failed to start VM', 'Close', { duration: 3000 });
        }
        this.isLoading = false;
      },
      error: (error) => {
        console.error('Failed to start VM:', error);
        this.snackBar.open('Failed to start VM', 'Close', { duration: 3000 });
        this.isLoading = false;
      }
    });
  }
  
  stopVM() {
    this.isLoading = true;
    this.http.post<any>('/api/vm/stop', {}).subscribe({
      next: (response) => {
        if (response.success) {
          this.snackBar.open('VM stopped successfully', 'Close', { duration: 3000 });
          this.loadVMStatus();
        } else {
          this.snackBar.open(response.message || 'Failed to stop VM', 'Close', { duration: 3000 });
        }
        this.isLoading = false;
      },
      error: (error) => {
        console.error('Failed to stop VM:', error);
        this.snackBar.open('Failed to stop VM', 'Close', { duration: 3000 });
        this.isLoading = false;
      }
    });
  }
  
  updateConfig() {
    if (!this.vmStatus?.config) return;
    
    this.isLoading = true;
    this.http.post<any>('/api/vm/config', this.vmStatus.config).subscribe({
      next: (response) => {
        if (response.success) {
          this.snackBar.open('VM configuration updated successfully', 'Close', { duration: 3000 });
        } else {
          this.snackBar.open(response.error || 'Failed to update VM configuration', 'Close', { duration: 3000 });
        }
        this.isLoading = false;
      },
      error: (error) => {
        console.error('Failed to update VM config:', error);
        this.snackBar.open('Failed to update VM configuration', 'Close', { duration: 3000 });
        this.isLoading = false;
      }
    });
  }
  
  onCpuChange(event: any) {
    // ngModel already updated currentCpus, just update the config
    if (this.vmStatus?.config) {
      this.vmStatus.config.cpus = this.currentCpus;
    }
  }
  
  onMemoryChange(event: any) {
    // ngModel already updated currentMemory, just update the config
    if (this.vmStatus?.config) {
      this.vmStatus.config.memory = `${this.currentMemory}GB`;
    }
  }
  
  onSwapChange(event: any) {
    // ngModel already updated currentSwap, just update the config
    if (this.vmStatus?.config) {
      this.vmStatus.config.swap = `${this.currentSwap}GB`;
    }
  }
  
  onDiskChange(disk: string) {
    if (this.vmStatus?.config) {
      this.vmStatus.config.disk = disk;
    }
  }
}
