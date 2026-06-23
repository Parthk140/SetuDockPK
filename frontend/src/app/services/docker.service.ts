import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject } from 'rxjs';
import { map } from 'rxjs/operators';
import { Container, ContainerStats, ContainerAction } from '../models/container.model';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class DockerService {
  private apiUrl = environment.apiUrl;
  private containersSubject = new BehaviorSubject<Container[]>([]);
  private statsSubject = new BehaviorSubject<ContainerStats[]>([]);

  constructor(private http: HttpClient) {
    // Don't start polling immediately - wait for setup check
    this.checkSetupAndStartPolling();
  }

  // Get containers as observable
  get containers$(): Observable<Container[]> {
    return this.containersSubject.asObservable();
  }

  // Get stats as observable
  get stats$(): Observable<ContainerStats[]> {
    return this.statsSubject.asObservable();
  }

  // List all containers
  listContainers(): Observable<Container[]> {
    return this.http.get<Container[]>(`${this.apiUrl}/containers`);
  }

  // Start a container
  startContainer(id: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/containers/${id}/start`, {});
  }

  // Stop a container
  stopContainer(id: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/containers/${id}/stop`, {});
  }

  // Restart a container
  restartContainer(id: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/containers/${id}/restart`, {});
  }

  // Start all containers
  startAllContainers(): Observable<any> {
    return this.http.post(`${this.apiUrl}/containers/start-all`, {});
  }

  // Stop all containers
  stopAllContainers(): Observable<any> {
    return this.http.post(`${this.apiUrl}/containers/stop-all`, {});
  }

  // Get container stats
  getContainerStats(containerId: string): Observable<ContainerStats> {
    return this.http.get<any>(`${this.apiUrl}/cpu-usage/container/${containerId}`).pipe(
      map((response: any) => ({
        containerId: response.containerId || containerId,
        cpuUsage: response.cpuUsage || 0,
        memoryUsage: response.memoryUsage || 0,
        networkRx: response.networkRx || 0,
        networkTx: response.networkTx || 0,
        timestamp: response.timestamp || Date.now()
      }))
    );
  }

  // Get host CPU usage
  getHostCpuUsage(): Observable<any> {
    return this.http.get(`${this.apiUrl}/cpu-usage/host`);
  }

  // Get container logs
  getContainerLogs(containerId: string, tail: number = 100): Observable<string> {
    return this.http.get(`${this.apiUrl}/logs/${containerId}?tail=${tail}`, { responseType: 'text' });
  }

  // Stream container logs
  streamContainerLogs(containerId: string): Observable<any> {
    return this.http.get(`${this.apiUrl}/logs/${containerId}/stream`, { responseType: 'text' });
  }

  // Remove container
  removeContainer(id: string, force: boolean = false): Observable<any> {
    return this.http.delete(`${this.apiUrl}/containers/${id}?force=${force}`);
  }

  // Remove all stopped containers
  removeAllStoppedContainers(): Observable<any> {
    return this.http.delete(`${this.apiUrl}/containers/stopped`);
  }

  // Clear unused images
  clearUnusedImages(): Observable<any> {
    return this.http.delete(`${this.apiUrl}/images/unused`);
  }

  // Get Docker status
  getDockerStatus(): Observable<any> {
    return this.http.get(`${this.apiUrl}/containers/status`);
  }

  // Manual refresh method for when containers are created/deleted
  refreshData(): void {
    this.refreshContainers();
    this.refreshStats();
  }

  // Check if setup is required before starting polling
  private checkSetupAndStartPolling(): void {
    this.http.get('/api/docker/system-info').subscribe(
      (systemInfo: any) => {
        if (!systemInfo.setupRequired) {
          // Setup not required - start polling
          this.startPolling();
        } else {
          console.log('🔍 DockerService: Setup required, not starting polling');
        }
      },
      (error: any) => {
        console.log('⚠️ DockerService: Could not check system info, not starting polling');
      }
    );
  }

  // Private method to start polling for container updates
  private startPolling(): void {
    // Initial load
    this.refreshContainers();
    this.refreshStats();
    
    // Then poll every 30 seconds (much less aggressive)
    setInterval(() => {
      this.refreshContainers();
      this.refreshStats();
    }, 30000);
  }

  // Refresh containers list
  private refreshContainers(): void {
    this.listContainers().subscribe(
      containers => this.containersSubject.next(containers || []),
      error => console.error('Error fetching containers:', error)
    );
  }

  // Refresh container stats
  private refreshStats(): void {
    const currentContainers = this.containersSubject.value || [];
    currentContainers.forEach(container => {
      this.getContainerStats(container.id).subscribe(
        stats => {
          const currentStats = this.statsSubject.value;
          const updatedStats = currentStats.filter(s => s.containerId !== container.id);
          updatedStats.push(stats);
          this.statsSubject.next(updatedStats);
        },
        error => console.error(`Error fetching stats for container ${container.id}:`, error)
      );
    });
  }

  // Execute command inside container
  executeCommandInContainer(containerId: string, command: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/containers/${containerId}/exec`, {
      command: command
    });
  }

  // Execute IDE command
  executeIdeCommand(command: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/settings/ide/execute`, {
      command: command
    });
  }
}
