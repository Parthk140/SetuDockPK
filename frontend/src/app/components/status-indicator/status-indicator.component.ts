import { Component, OnInit, OnDestroy } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { interval, Subscription } from 'rxjs';

interface VMStatus {
  running: boolean;
  dockerEndpoint?: string;
  status: 'connected' | 'connecting' | 'failure' | 'checking';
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

@Component({
  selector: 'app-status-indicator',
  templateUrl: './status-indicator.component.html',
  styleUrls: ['./status-indicator.component.scss']
})
export class StatusIndicatorComponent implements OnInit, OnDestroy {
  
  vmStatus: VMStatus | null = null;
  private statusCheckInterval: Subscription | null = null;
  private consecutiveFailures = 0;
  private readonly pollIntervalMs = 5000; // 5s
  private readonly pollMaxMs = 180000; // 3 minutes
  private readonly failureThreshold = this.pollMaxMs / this.pollIntervalMs; // 36
  
  constructor(private http: HttpClient) {}
  
  ngOnInit() {
    this.vmStatus = { running: false, status: 'checking' };
    this.checkStatus();
    // Check status every 5 seconds
    this.statusCheckInterval = interval(this.pollIntervalMs).subscribe(() => {
      this.checkStatus();
    });
    // Stop polling after 3 minutes if still not connected
    setTimeout(() => {
      if (this.statusCheckInterval) {
        this.statusCheckInterval.unsubscribe();
        this.statusCheckInterval = null;
        // If not connected by now, mark as failure
        if (!this.vmStatus || this.vmStatus.status !== 'connected') {
          this.vmStatus = { running: false, status: 'failure', dockerEndpoint: 'tcp://127.0.0.1:2375' };
        }
      }
    }, this.pollMaxMs);
  }
  
  ngOnDestroy() {
    if (this.statusCheckInterval) {
      this.statusCheckInterval.unsubscribe();
    }
  }
  
  checkStatus() {
    this.http.get<SystemDetail>('/api/docker/system-detail').subscribe({
      next: (detail) => {
        const connected = !!detail && detail.dockerApiReady === true
          && detail.containerdStatus === 'running'
          && detail.dockerdStatus === 'running';

        let status: VMStatus['status'];
        if (connected) {
          this.consecutiveFailures = 0;
          status = 'connected';
        } else if (detail && detail.distroExists) {
          // Distro exists but not yet ready -> connecting until threshold
          this.consecutiveFailures++;
          status = this.consecutiveFailures >= this.failureThreshold ? 'failure' : 'connecting';
        } else {
          // No distro or API down without distro
          this.consecutiveFailures++;
          status = 'failure';
        }

        this.vmStatus = {
          running: status === 'connected',
          dockerEndpoint: 'tcp://127.0.0.1:2375',
          status
        };
      },
      error: (error) => {
        console.error('Failed to check system detail:', error);
        this.consecutiveFailures++;
        const status: VMStatus['status'] = this.consecutiveFailures >= this.failureThreshold ? 'failure' : 'connecting';
        this.vmStatus = { running: false, status };
      }
    });
  }
  
  getStatusText(): string {
    if (!this.vmStatus) return 'Checking...';
    switch (this.vmStatus.status) {
      case 'connected': return 'Connected';
      case 'connecting': return 'Connecting…';
      case 'failure': return 'Disconnected';
      default: return 'Checking…';
    }
  }
  
  getStatusIcon(): string {
    if (!this.vmStatus) return 'hourglass_empty';
    switch (this.vmStatus.status) {
      case 'connected': return 'check_circle';
      case 'connecting': return 'hourglass_empty';
      case 'failure': return 'error';
      default: return 'hourglass_empty';
    }
  }
  
  getStatusColor(): string {
    if (!this.vmStatus) return 'warn';
    switch (this.vmStatus.status) {
      case 'connected': return 'primary';
      case 'connecting': return 'accent';
      case 'failure': return 'warn';
      default: return 'warn';
    }
  }
}
