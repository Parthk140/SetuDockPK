import { Component, OnDestroy, OnInit } from '@angular/core';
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
export class AppComponent implements OnInit, OnDestroy {
  private statusTimer: any;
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
    this.statusTimer = setInterval(() => this.checkConnectionStatus(true), 10000);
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

  /**
   * Updates the header status. Runs on load and every 10s (quietly), so the indicator follows
   * Docker coming up or going down instead of being decided once at page load.
   */
  checkConnectionStatus(quiet = false): void {
    if (!quiet) {
      this.isConnecting = true;
    }
    this.http.get<any>('/api/setup/status').subscribe({
      next: (s) => {
        const wasConnected = this.isConnected;
        this.isConnected = s.setupRequired === false;
        this.isConnecting = !this.isConnected && !!s.setupInProgress;
        if (this.isConnected && !wasConnected) {
          this.dockerService.refreshData();
        }
      },
      error: () => {
        this.isConnected = false;
        this.isConnecting = false;
      }
    });
  }

  /** Refresh button: re-checks, and if Docker isn't answering, (re)starts the engine. */
  refreshConnection(): void {
    if (this.isConnecting) {
      return;
    }
    this.isConnecting = true;
    this.http.get<any>('/api/setup/status').subscribe({
      next: (s) => {
        if (s.setupRequired === false) {
          this.isConnected = true;
          this.isConnecting = false;
          this.dockerService.refreshData();
          return;
        }
        // Not answering: start Docker (joins a start that's already running)
        this.http.post('/api/setup/start', {}).subscribe({
          next: () => this.checkConnectionStatus(true),
          error: () => { this.isConnecting = false; }
        });
      },
      error: () => { this.isConnecting = false; }
    });
  }

  ngOnDestroy(): void {
    clearInterval(this.statusTimer);
  }

  confirmShutdown(): void {
    if (confirm('Power off SetuDock PK? This will close the app.')) {
      this.powerService.shutdown().subscribe();
    }
  }
}
