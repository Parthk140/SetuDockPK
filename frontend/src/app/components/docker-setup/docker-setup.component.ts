import { Component, OnInit, OnDestroy, Output, EventEmitter, Optional } from '@angular/core';
import { withApiToken } from '../../services/api-token';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { MatDialogRef } from '@angular/material/dialog';

// Make Math available in template
declare const Math: any;

interface SystemInfo {
  wslAvailable: boolean;
  setupRequired: boolean;
  setuDockInstalled: boolean;
}

interface SystemDetail {
  distroName: string;
  distroExists: boolean;
  containerdStatus: string;
  dockerdStatus: string;
  dockerApiReady: boolean;
  dockerVersion: string;
  containerCount: number;
}

interface DockerStatus {
  running: boolean;
  version: string;
  status: string;
}

interface SetupProgress {
  step: number;
  totalSteps: number;
  currentStep: string;
  details: string;
  bytesDownloaded: number;
  totalBytes: number;
  speedMBps: number;
  percentage: number;
}

@Component({
  selector: 'app-docker-setup',
  templateUrl: './docker-setup.component.html',
  styleUrls: ['./docker-setup.component.css']
})
export class DockerSetupComponent implements OnInit, OnDestroy {
  @Output() setupCompleteEvent = new EventEmitter<boolean>();
  
  systemInfo: SystemInfo | null = null;
  dockerStatus: DockerStatus | null = null;
  setupInProgress = false;
  setupComplete = false;
  setupError = '';
  loading = true;
  setupProgress: SetupProgress | null = null;
  systemDetail: SystemDetail | null = null;
  private progressInterval: any = null;
  private downloadInterval: any = null;
  redirectCountdown = 5;
  private redirectTimer: any = null;
  
  // Make Math available in template
  Math = Math;
  
  private setSetupComplete(value: boolean) {
    this.setupComplete = value;
    if (value) {
      this.setupCompleteEvent.emit(true);
    }
  }
  
  constructor(
    private http: HttpClient,
    private router: Router,
    @Optional() private dialogRef: MatDialogRef<DockerSetupComponent>
  ) {}
  
  ngOnInit() {
    this.checkSystemInfo();
  }
  
  checkSystemInfo() {
    this.loading = true;
    this.http.get<SystemInfo>('/api/docker/system-info')
      .subscribe({
        next: (info) => {
          this.systemInfo = info;
          this.loading = false;
          if (info.setuDockInstalled) {
            this.setSetupComplete(true);
            this.setupInProgress = false;
            this.checkDockerStatus();
          }

          if (info.setupRequired === false) {
            this.setSetupComplete(true);
            this.checkDockerStatus();
          } else if (info.wslAvailable && !this.setupInProgress && !this.setupError) {
            // Start (or finish) Docker automatically - no click needed. If the backend is
            // already starting the engine, this just waits for it and shows progress; on a
            // fresh machine it runs the first-time setup. The button remains for retries.
            this.startDockerSetup();
          }

          // Also fetch detailed status to drive UI visibility conditions
          this.http.get<SystemDetail>('/api/docker/system-detail')
            .subscribe({
              next: (detail) => { this.systemDetail = detail; },
              error: () => { this.systemDetail = null; }
            });
        },
        error: (error) => {
          console.error('Failed to get system info:', error);
          this.loading = false;
        }
      });
  }
  
  checkDockerStatus() {
    this.http.get<DockerStatus>('/api/docker/status')
      .subscribe({
        next: (status) => {
          this.dockerStatus = status;
        },
        error: (error) => {
          console.error('Failed to get Docker status:', error);
        }
      });
  }

  
  /** Retry after an error: clears it and starts Docker again (joins a start already running). */
  retrySetup() {
    this.setupError = '';
    this.setupComplete = false;
    this.systemInfo = this.systemInfo ? { ...this.systemInfo, setupRequired: true, setuDockInstalled: false } : this.systemInfo;
    this.startDockerSetup();
  }

  startDockerSetup() {
    if (this.systemInfo?.setuDockInstalled || this.systemInfo?.setupRequired === false) {
      this.setupComplete = true;
      return;
    }

    if (!this.systemInfo?.wslAvailable) {
      this.setupError = 'WSL is not available. Please enable Windows Subsystem for Linux in Windows Features first.';
      return;
    }

    this.setupInProgress = true;
    this.setupError = '';
    this.setupComplete = false;
    this.setupProgress = null;

    this.http.post<any>('/api/setup/start', {})
      .subscribe({
        next: (response) => {
          console.log('🚀 Setup started with session ID:', response.sessionId);
          this.connectToProgressUpdates(response.sessionId);
          // Also start fallback polling in case SSE fails
          this.pollDownloadProgress();
        },
        error: (error) => {
          this.setupError = 'Failed to start setup: ' + error.message;
          this.setupInProgress = false;
        }
      });
  }
  
  private connectToProgressUpdates(sessionId: string) {
    console.log('📡 Connecting to progress updates for session:', sessionId);
    
    const eventSource = new EventSource(withApiToken(`/api/setup/progress/${sessionId}`));
    let sseWorking = false;
    
    eventSource.onopen = (event) => {
      console.log('✅ SSE connection opened for session:', sessionId);
      console.log('🔗 EventSource readyState:', eventSource.readyState);
      sseWorking = true;
    };
    
    // Listen for progress events specifically
    eventSource.addEventListener('progress', (event) => {
      try {
        console.log('📨 Raw SSE progress event received:', event.data);
        const data = JSON.parse(event.data);
        console.log('📊 Parsed progress update:', data);
        
        // Update progress based on the data from backend
        this.setupProgress = {
          step: this.getStepFromStatus(data.status) || 1,
          totalSteps: 14, // Updated total steps in WSLDistroSetupService
          currentStep: data.message || 'Starting setup...',
          details: data.details || '',
          percentage: Number(data.percentage) || 0,
          bytesDownloaded: Number(data.bytesDownloaded) || 0,
          totalBytes: Number(data.totalBytes) || 0,
          speedMBps: Number(data.speedMBps) || 0
        };
        
        console.log('🔄 Updated setupProgress:', this.setupProgress);
        console.log('📈 Progress percentage:', this.setupProgress.percentage);
        console.log('🔍 Percentage type:', typeof this.setupProgress.percentage);
        console.log('🔍 Percentage value:', this.setupProgress.percentage);
        
        // Check if setup is complete
        if (data.status === 'COMPLETED') {
          this.setupComplete = true;
          this.setupInProgress = false;
          eventSource.close();
          console.log('✅ Setup completed successfully');
          this.startCelebrationAndRedirect();
        } else if (data.status === 'ERROR') {
          this.setupError = data.details || 'Setup failed';
          this.setupInProgress = false;
          eventSource.close();
          console.error('❌ Setup failed:', data.details);
        }
      } catch (error) {
        console.error('❌ Error parsing progress update:', error);
        console.error('Raw event data:', event.data);
      }
    });

    // Also listen for connection confirmation
    eventSource.addEventListener('connected', (event) => {
      console.log('✅ SSE connection confirmed:', event.data);
    });

    // Fallback: Listen for any message event (in case event names don't work)
    eventSource.onmessage = (event) => {
      console.log('📨 Fallback SSE message received:', event.data);
      // Try to parse as progress update
      try {
        const data = JSON.parse(event.data);
        if (data.status && data.percentage !== undefined) {
          console.log('📊 Fallback: Parsed as progress update:', data);
          this.setupProgress = {
            step: this.getStepFromStatus(data.status) || 1,
            totalSteps: 14,
            currentStep: data.message || 'Starting setup...',
            details: data.details || '',
            percentage: Number(data.percentage) || 0,
            bytesDownloaded: Number(data.bytesDownloaded) || 0,
            totalBytes: Number(data.totalBytes) || 0,
            speedMBps: Number(data.speedMBps) || 0
          };
          console.log('🔄 Fallback: Updated setupProgress:', this.setupProgress);
        }
      } catch (error) {
        console.log('📨 Fallback: Non-JSON message:', event.data);
      }
    };
    
    eventSource.onerror = (error) => {
      console.error('❌ SSE connection error:', error);
      console.error('EventSource readyState:', eventSource.readyState);
      if (!sseWorking) {
        console.log('🔄 SSE not working, falling back to polling...');
        this.startProgressPolling(sessionId);
      }
    };
    
    // Fallback: If no SSE messages received within 10 seconds, start polling
    setTimeout(() => {
      if (!sseWorking) {
        console.log('⏰ No SSE messages received, starting fallback polling...');
        this.startProgressPolling(sessionId);
      }
    }, 10000);
  }
  
  private startProgressPolling(sessionId: string) {
    console.log('🔄 Starting progress polling for session:', sessionId);
    
    const pollInterval = setInterval(() => {
      if (!this.setupInProgress) {
        clearInterval(pollInterval);
        return;
      }
      
      // Poll the progress endpoint directly
      this.http.get(`/api/setup/session/${sessionId}`).subscribe({
        next: (progress: any) => {
          console.log('📊 Polled progress update:', progress);
          
          if (progress) {
            this.setupProgress = {
              step: this.getStepFromStatus(progress.status) || 1,
              totalSteps: 14,
              currentStep: progress.message || 'Starting setup...',
              details: progress.details || '',
              percentage: Number(progress.percentage) || 0,
              bytesDownloaded: Number(progress.bytesDownloaded) || 0,
              totalBytes: Number(progress.totalBytes) || 0,
              speedMBps: Number(progress.speedMBps) || 0
            };
            
            console.log('🔄 Updated setupProgress via polling:', this.setupProgress);
            console.log('📈 Progress percentage via polling:', this.setupProgress.percentage);
            
            if (progress.status === 'COMPLETED') {
              this.setSetupComplete(true);
              this.setupInProgress = false;
              clearInterval(pollInterval);
              console.log('✅ Setup completed (via polling)');
              this.startCelebrationAndRedirect();
            } else if (progress.status === 'ERROR') {
              this.setupError = progress.details || 'Setup failed';
              this.setupInProgress = false;
              clearInterval(pollInterval);
              console.error('❌ Setup failed (via polling):', progress.details);
            }
          }
        },
        error: (error) => {
          console.error('❌ Error polling progress:', error);
        }
      });
    }, 2000); // Poll every 2 seconds for more responsive updates
  }

  private pollDownloadProgress() {
    // Fallback polling mechanism if SSE fails
    console.log('🔄 Starting fallback polling for setup progress...');
    
    const pollInterval = setInterval(() => {
      if (!this.setupInProgress) {
        clearInterval(pollInterval);
        return;
      }
      
      // Poll the setup status endpoint
      this.http.get('/api/setup/status').subscribe({
        next: (status: any) => {
          console.log('📊 Polled setup status:', status);
          if (status.setupRequired === false) {
            this.setSetupComplete(true);
            this.setupInProgress = false;
            clearInterval(pollInterval);
            console.log('✅ Setup completed (via polling)');
            this.startCelebrationAndRedirect();
          }
        },
        error: (error) => {
          console.error('❌ Error polling setup status:', error);
        }
      });
    }, 5000); // Poll every 5 seconds
  }
  
  private resetProgress() {
    // Clear any existing progress intervals
    if (this.progressInterval) {
      clearInterval(this.progressInterval);
      this.progressInterval = null;
    }
    if (this.downloadInterval) {
      clearInterval(this.downloadInterval);
      this.downloadInterval = null;
    }
  }
  
  private simulateProgressUpdates() {}
  
  private simulateDownloadProgress(step: any) {}
  
  // Parse progress information from status messages
  parseProgressFromStatus(status: string): SetupProgress | null {
    // Example: "Step 2/6: Installing Ubuntu Linux - Downloading Ubuntu distribution (~1.2GB) (2.45 MB/s) [45.2%]"
    const stepMatch = status.match(/Step (\d+)\/(\d+): (.+?) - (.+?)(?: \((.+?) MB\/s\))?(?: \[(.+?)%\])?/);
    
    if (stepMatch) {
      const step = parseInt(stepMatch[1]);
      const totalSteps = parseInt(stepMatch[2]);
      const currentStep = stepMatch[3];
      const details = stepMatch[4];
      const speedMBps = stepMatch[5] ? parseFloat(stepMatch[5]) : 0;
      
      // Extract file size from details
      let totalBytes = 0;
      let bytesDownloaded = 0;
      
      if (details.includes('Ubuntu distribution (~1.2GB)')) {
        totalBytes = 1200000000; // 1.2GB
      } else if (details.includes('Docker packages (~500MB)')) {
        totalBytes = 500000000; // 500MB
      }
      
      // Calculate downloaded bytes based on percentage if available
      if (stepMatch[6]) {
        const percentage = parseFloat(stepMatch[6]);
        bytesDownloaded = Math.round((percentage / 100) * totalBytes);
      }
      
      return {
        step,
        totalSteps,
        currentStep,
        details,
        bytesDownloaded,
        totalBytes,
        speedMBps,
        percentage: stepMatch[6] ? parseFloat(stepMatch[6]) : 0
      };
    }
    
    return null;
  }
  
  private pollDockerStatus() {
    const interval = setInterval(() => {
      this.checkSystemInfo();
      if (this.systemInfo?.setuDockInstalled) {
        clearInterval(interval);
        this.checkDockerStatus();
      }
    }, 5000); // Check every 5 seconds
    
    // Stop polling after 10 minutes
    setTimeout(() => clearInterval(interval), 600000);
  }
  
  
  getSetupButtonText(): string {
    if (this.setupInProgress) {
      return 'Setting up Docker...';
    }
    if (this.setupComplete) {
      return 'Setup Complete!';
    }
    return 'Setup Docker Automatically';
  }
  
  getSetupButtonDisabled(): boolean {
    return this.setupInProgress || this.setupComplete || !this.systemInfo?.wslAvailable;
  }
  
  getStatusIcon(): string {
    if (this.dockerStatus?.running) {
      return 'check_circle';
    }
    if (this.systemInfo?.setuDockInstalled) {
      return 'warning';
    }
    return 'error';
  }
  
  getStatusColor(): string {
    if (this.dockerStatus?.running) {
      return 'success';
    }
    if (this.systemInfo?.setuDockInstalled) {
      return 'warn';
    }
    return 'error';
  }
  
  getStatusText(): string {
    if (this.dockerStatus?.running) {
      return 'Docker is running';
    }
    if (this.systemInfo?.setuDockInstalled) {
      return 'Docker installed but not running';
    }
    if (this.systemInfo?.wslAvailable) {
      return 'WSL available, Ubuntu installation required';
    }
    return 'WSL not available';
  }
  
  formatFileSize(bytes: number): string {
    if (bytes === 0) return '0 B';
    const k = 1024;
    const sizes = ['B', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  }
  
  startCelebrationAndRedirect(): void {
    console.log('🎉 Starting celebration and redirect countdown...');
    
    // Start countdown
    this.redirectCountdown = 5;
    this.redirectTimer = setInterval(() => {
      this.redirectCountdown--;
      console.log(`⏱️ Redirecting in ${this.redirectCountdown} seconds...`);
      
      if (this.redirectCountdown <= 0) {
        this.goToHomePage();
      }
    }, 1000);
  }
  
  goToHomePage(): void {
    console.log('🏠 Redirecting to home page...');
    
    // Clear the timer if it's still running
    if (this.redirectTimer) {
      clearInterval(this.redirectTimer);
      this.redirectTimer = null;
    }
    
    // Close the dialog with success result
    this.dialogRef.close({ setupComplete: true });
    
    // Navigate to home page
    this.router.navigate(['/']);
  }
  
  ngOnDestroy(): void {
    // Clean up timers
    if (this.redirectTimer) {
      clearInterval(this.redirectTimer);
    }
    if (this.progressInterval) {
      clearInterval(this.progressInterval);
    }
    if (this.downloadInterval) {
      clearInterval(this.downloadInterval);
    }
  }
  
  getDownloadProgress(): string {
    if (!this.setupProgress || this.setupProgress.totalBytes === 0) return '';
    
    const downloaded = this.formatFileSize(this.setupProgress.bytesDownloaded);
    const total = this.formatFileSize(this.setupProgress.totalBytes);
    const percentage = Math.round((this.setupProgress.bytesDownloaded / this.setupProgress.totalBytes) * 100);
    
    return `${downloaded} / ${total} (${percentage}%)`;
  }
  
  getSpeedText(): string {
    if (!this.setupProgress || this.setupProgress.speedMBps === 0) return '';
    return `${this.setupProgress.speedMBps.toFixed(2)} MB/s`;
  }
  
  getTotalBytes(): number {
    return this.setupProgress?.totalBytes || 0;
  }
  
  getStepFromStatus(status: string): number {
    const statusMap: { [key: string]: number } = {
      'CHECKING_DISTRO': 1,
      'DOWNLOADING_ROOTFS': 2,
      'IMPORTING_DISTRO': 3,
      'CONFIGURING_DISTRO': 4,
      'DEPLOYING_BINARIES': 5,
      'VERIFYING_BINARIES': 6,
      'FIXING_PERMISSIONS': 7,
      'INSTALLING_DOCKER_CLI': 8,
      'INSTALLING_DOCKER_COMPOSE': 9,
      'STARTING_SERVICES': 10,
      'VERIFYING_SERVICES': 11,
      'INSTALLING_COMPOSE_PLUGIN': 12,
      'FINAL_VERIFICATION': 13,
      'COMPLETED': 14
    };
    return statusMap[status] || 1;
  }
}
