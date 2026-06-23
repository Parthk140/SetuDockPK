import { Component, OnInit, OnDestroy } from '@angular/core';
import { Subscription } from 'rxjs';
import { DockerService } from '../../services/docker.service';
import { ThemeService } from '../../services/theme.service';
import { Container, ContainerStats } from '../../models/container.model';
import { ChartData } from 'chart.js';

@Component({
  selector: 'app-dashboard',
  templateUrl: './dashboard.component.html',
  styleUrls: ['./dashboard.component.scss']
})
export class DashboardComponent implements OnInit, OnDestroy {
  containers: Container[] = [];
  stats: ContainerStats[] = [];
  hostCpuUsage = 0;
  totalMemoryUsage = 0;
  totalMemory = 8 * 1024 * 1024 * 1024; // 8GB default
  totalNetworkRx = 0;
  totalNetworkTx = 0;
  totalDiskUsage = 0;
  totalDisk = 500 * 1024 * 1024 * 1024; // 500GB default

  // Simulate some realistic data for demo purposes
  ngOnInit(): void {
    // Initialize with some demo data
    this.initializeDemoData();
    
    this.subscriptions.push(
      this.dockerService.containers$.subscribe(containers => {
        this.containers = containers;
        this.updateMetrics();
      })
    );

    this.subscriptions.push(
      this.dockerService.stats$.subscribe(stats => {
        this.stats = stats;
        this.updateMetrics();
      })
    );

    // Simulate periodic updates
    setInterval(() => {
      this.updateMetrics();
    }, 5000);
  }

  private initializeDemoData(): void {
    // Set realistic demo values with some variation
    this.hostCpuUsage = Math.random() * 0.4 + 0.1; // Random between 10-50%
    this.totalMemoryUsage = 3.2 * 1024 * 1024 * 1024; // 3.2GB
    this.totalNetworkRx = 7.5 * 1024 * 1024; // 7.5 MB/s
    this.totalNetworkTx = 12.3 * 1024 * 1024; // 12.3 MB/s
    this.totalDiskUsage = 120 * 1024 * 1024 * 1024; // 120GB
  }

  private updateMetrics(): void {
    // Update metrics based on actual container data
    if (this.stats.length > 0) {
      this.totalMemoryUsage = this.stats.reduce((sum, stat) => sum + (stat.memoryUsage || 0), 0);
      this.totalNetworkRx = this.stats.reduce((sum, stat) => sum + (stat.networkRx || 0), 0);
      this.totalNetworkTx = this.stats.reduce((sum, stat) => sum + (stat.networkTx || 0), 0);
      
      // Calculate CPU usage from container stats
      const totalCpuUsage = this.stats.reduce((sum, stat) => sum + (stat.cpuUsage || 0), 0);
      this.hostCpuUsage = Math.min(totalCpuUsage, 1.0); // Cap at 100%
    } else {
      // Simulate dynamic CPU usage when no real stats available
      this.hostCpuUsage = Math.random() * 0.4 + 0.1; // Random between 10-50%
    }
  }

  // Chart data
  cpuChartData: ChartData<'doughnut'> = { datasets: [], labels: [] };
  memoryChartData: ChartData<'bar'> = { datasets: [], labels: [] };
  networkChartData: ChartData<'line'> = { datasets: [], labels: [] };

  private subscriptions: Subscription[] = [];

  constructor(
    public dockerService: DockerService,
    public themeService: ThemeService
  ) {}


  ngOnDestroy(): void {
    this.subscriptions.forEach(sub => sub.unsubscribe());
  }


  private updateCharts(): void {
    const now = Date.now();
    
    // CPU Chart Data
    this.cpuChartData = {
      labels: this.stats.map(stat => this.getContainerName(stat.containerId)),
      datasets: [{
        data: this.stats.map(stat => stat.cpuUsage),
        backgroundColor: ['#FF6384', '#36A2EB', '#FFCE56', '#4BC0C0']
      }]
    };

    // Memory Chart Data
    this.memoryChartData = {
      labels: this.stats.map(stat => this.getContainerName(stat.containerId)),
      datasets: [{
        data: this.stats.map(stat => stat.memoryUsage),
        backgroundColor: ['#FF6384', '#36A2EB', '#FFCE56', '#4BC0C0']
      }]
    };

    // Network Chart Data
    this.networkChartData = {
      labels: this.stats.map(stat => this.getContainerName(stat.containerId)),
      datasets: [{
        data: this.stats.map(stat => stat.networkRx + stat.networkTx),
        borderColor: '#36A2EB',
        fill: false
      }]
    };
  }

  private getContainerName(containerId: string): string {
    const container = this.containers.find(c => c.id === containerId);
    return container ? container.name : containerId.substring(0, 12);
  }

  getRunningContainers(): number {
    return this.containers.filter(c => c.status === 'running').length;
  }

  getStoppedContainers(): number {
    return this.containers.filter(c => c.status === 'exited').length;
  }

  getTotalContainers(): number {
    return this.containers.length;
  }

  getCpuUsageClass(usage: number): string {
    if (usage > 80) return 'cpu-usage-high';
    if (usage > 50) return 'cpu-usage-medium';
    return 'cpu-usage-low';
  }

  getStatusClass(status: string): string {
    switch (status.toLowerCase()) {
      case 'running': return 'status-running';
      case 'exited': return 'status-stopped';
      case 'paused': return 'status-paused';
      default: return 'status-stopped';
    }
  }

  formatBytes(bytes: number): string {
    if (!bytes || bytes === 0 || isNaN(bytes)) return '0 B';
    const k = 1024;
    const sizes = ['B', 'KB', 'MB', 'GB', 'TB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i];
  }

  formatPercentage(value: number): string {
    if (!value || isNaN(value)) return '0.0%';
    return (value * 100).toFixed(1) + '%';
  }

  formatNetworkSpeed(bytes: number): string {
    if (!bytes || bytes === 0 || isNaN(bytes)) return '0 B/s';
    const k = 1024;
    const sizes = ['B/s', 'KB/s', 'MB/s', 'GB/s'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return parseFloat((bytes / Math.pow(k, i)).toFixed(1)) + ' ' + sizes[i];
  }

  // New methods for modern dashboard
  toggleTheme(): void {
    this.themeService.toggleTheme();
  }

  getMemoryProgressOffset(): number {
    const percentage = (this.totalMemoryUsage / this.totalMemory) * 100;
    const circumference = 2 * Math.PI * 50; // radius = 50
    return circumference - (percentage / 100) * circumference;
  }

  getDiskUsagePercentage(): number {
    return (this.totalDiskUsage / this.totalDisk) * 100;
  }

  getNetworkBarHeight(bytes: number): number {
    const maxHeight = 20;
    const maxBytes = 1024 * 1024; // 1MB/s
    return Math.min((bytes / maxBytes) * maxHeight, maxHeight);
  }

  getContainerCpuUsage(containerId: string): number {
    const containerStats = this.stats.find(s => s.containerId === containerId);
    return containerStats ? containerStats.cpuUsage * 100 : 0;
  }

  getContainerMemoryUsage(containerId: string): number {
    const containerStats = this.stats.find(s => s.containerId === containerId);
    return containerStats ? containerStats.memoryUsage : 0;
  }
}
