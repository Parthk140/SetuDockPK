import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { DockerService } from './services/docker.service';
import { ThemeService } from './services/theme.service';
import { PowerService } from './services/power.service';
import { Container } from './models/container.model';
import { Observable } from 'rxjs';

@Component({
  selector: 'app-root',
  templateUrl: './app.component.html',
  styleUrls: ['./app.component.scss']
})
export class AppComponent implements OnInit {
  title = 'SetuDock - Docker Desktop Alternative';
  containers: Container[] = [];
  runningContainers = 0;
  totalContainers = 0;
  isConnected = false;
  isConnecting = false;
  isDarkMode = false;

  constructor(
    private router: Router,
    private http: HttpClient,
    public dockerService: DockerService,
    public themeService: ThemeService,
    private powerService: PowerService
  ) {}

  ngOnInit(): void {
    // Subscribe to containers
    this.dockerService.containers$.subscribe(containers => {
      this.containers = containers;
      this.runningContainers = containers.filter(c => c.status === 'running').length;
      this.totalContainers = containers.length;
    });

    // Subscribe to theme changes
    this.themeService.currentTheme$.subscribe(theme => {
      this.isDarkMode = theme.name === 'dark';
    });

    // Check Docker connection status
    this.checkConnectionStatus();
  }

  navigateTo(path: string): void {
    this.router.navigate([path]);
  }

  isActive(path: string): boolean {
    return this.router.url === path;
  }

  toggleTheme(): void {
    this.themeService.toggleTheme();
  }

  checkConnectionStatus(): void {
    // First check if setup is required
    this.isConnecting = true;
    
    // Check system info to see if setup is required
    this.http.get('/api/docker/system-info').subscribe(
      (systemInfo: any) => {
        if (systemInfo.setupRequired) {
          // Setup required - don't try to connect to Docker
          this.isConnected = false;
          this.isConnecting = false;
          console.log('🔍 App: Setup required, not checking Docker status');
        } else {
          // Setup not required - check Docker status
          this.dockerService.getDockerStatus().subscribe(
            (status: any) => {
              this.isConnected = status.dockerReady;
              this.isConnecting = false;
            },
            (error: any) => {
              this.isConnected = false;
              this.isConnecting = false;
            }
          );
        }
      },
      (error: any) => {
        // If system info fails, assume setup is required
        this.isConnected = false;
        this.isConnecting = false;
        console.log('⚠️ App: Could not check system info, assuming setup required');
      }
    );
  }

  confirmShutdown(): void {
    if (confirm('Power off SetuDock PK? This will close the app.')) {
      this.powerService.shutdown().subscribe();
    }
  }
}
