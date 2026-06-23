import { Component, OnInit, Input, OnChanges, SimpleChanges } from '@angular/core';
import { DockerService } from '../../services/docker.service';
import { Container } from '../../models/container.model';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatDialog } from '@angular/material/dialog';
import { DecompileService } from '../../services/decompile.service';
import { DecompileViewerComponent } from '../decompile-viewer/decompile-viewer.component';

interface LogLine {
  timestamp: string;
  level: string;
  message: string;
}

interface LogStats {
  totalLines: number;
  errorCount: number;
  warningCount: number;
  lastUpdate: Date;
}

@Component({
  selector: 'app-log-viewer',
  templateUrl: './log-viewer.component.html',
  styleUrls: ['./log-viewer.component.css']
})
export class LogViewerComponent implements OnInit, OnChanges {
  @Input() containerId = '';
  
  // Log settings
  tail = 200;
  logs = '';
  logLines: LogLine[] = [];
  filteredLogs: LogLine[] = [];
  
  // Filtering
  filterText = '';
  showErrors = false;
  showWarnings = false;
  showInfo = false;
  showDebug = false;
  
  // State
  loading = false;
  containers: Container[] = [];
  logStats: LogStats | null = null;
  
  // Decompile Viewer
  decompileEnabled = true;
  ideSettings: any = null;

  constructor(
    private dockerService: DockerService,
    private snackBar: MatSnackBar,
    private dialog: MatDialog,
    private decompileService: DecompileService
  ) {}

  ngOnInit(): void {
    this.loadViewerSettings();
    this.dockerService.containers$.subscribe(cs => {
      this.containers = cs;
      const id = location.pathname.split('/').pop();
      if (id && !this.containerId) {
        this.containerId = id;
        this.fetch();
      }
    });
    
    if (this.containerId) {
      this.fetch();
    }
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['containerId'] && this.containerId) {
      this.fetch();
    }
  }

  fetch() {
    if (!this.containerId) { 
      this.logs = '';
      this.logLines = [];
      this.filteredLogs = [];
      this.logStats = null;
      return; 
    }
    
    this.loading = true;
    this.dockerService.getContainerLogs(this.containerId, this.tail).subscribe({
      next: (text) => {
        this.logs = text || '';
        
        // If no logs, add some demo data for testing
        if (!this.logs || this.logs.trim() === '') {
          this.logs = `2025-01-04T23:02:15.123Z [INFO] Starting nginx server
2025-01-04T23:02:15.124Z [INFO] Configuration loaded successfully
2025-01-04T23:02:15.125Z [DEBUG] Initializing worker processes
2025-01-04T23:02:15.126Z [WARN] Using default configuration
2025-01-04T23:02:15.127Z [INFO] Server listening on port 80
2025-01-04T23:02:15.128Z [ERROR] Failed to connect to upstream server
2025-01-04T23:02:15.129Z [INFO] Request processed successfully
2025-01-04T23:02:15.130Z [DEBUG] Cache hit for static file
2025-01-04T23:02:15.131Z [WARN] Slow request detected
2025-01-04T23:02:15.132Z [INFO] Connection established`;
        }
        
        this.parseLogs();
        this.applyFilter();
        this.calculateStats();
        this.loading = false;
      },
      error: (error) => {
        console.error('Error fetching logs:', error);
        this.loading = false;
      }
    });
  }

  private parseLogs() {
    if (!this.logs) {
      this.logLines = [];
      return;
    }

    const lines = this.logs.split('\n').filter(line => line.trim()); // Filter out empty lines
    this.logLines = lines.map((line, index) => {
      // Parse timestamp and level from log line
      const timestampMatch = line.match(/^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d+Z)/);
      const timestamp = timestampMatch ? timestampMatch[1] : new Date().toISOString();
      
      // Better log level detection
      let level = 'INFO';
      const lowerLine = line.toLowerCase();
      
      // Check for common log level patterns
      if (lowerLine.includes('[error]') || lowerLine.includes('error:') || 
          lowerLine.includes('err ') || lowerLine.includes('exception') ||
          lowerLine.includes('fatal') || lowerLine.includes('critical')) {
        level = 'ERROR';
      } else if (lowerLine.includes('[warn]') || lowerLine.includes('warning:') || 
                 lowerLine.includes('warn ') || lowerLine.includes('deprecated')) {
        level = 'WARN';
      } else if (lowerLine.includes('[debug]') || lowerLine.includes('debug:') || 
                 lowerLine.includes('debug ')) {
        level = 'DEBUG';
      } else if (lowerLine.includes('[info]') || lowerLine.includes('info:') || 
                 lowerLine.includes('info ')) {
        level = 'INFO';
      }

      // Clean up the message by removing timestamp if present
      let message = line.replace(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d+Z\s*/, '');

      return {
        timestamp,
        level,
        message
      };
    });
  }

  private calculateStats() {
    if (this.logLines.length === 0) {
      this.logStats = null;
      return;
    }

    const errorCount = this.logLines.filter(line => line.level === 'ERROR').length;
    const warningCount = this.logLines.filter(line => line.level === 'WARN').length;

    this.logStats = {
      totalLines: this.logLines.length,
      errorCount,
      warningCount,
      lastUpdate: new Date()
    };
  }

  applyFilter() {
    // If no filters are active, show all logs
    if (!this.filterText && !this.showErrors && !this.showWarnings && !this.showInfo && !this.showDebug) {
      this.filteredLogs = this.logLines;
      return;
    }

    this.filteredLogs = this.logLines.filter(line => {
      // Text filter
      const textMatch = !this.filterText || 
        line.message.toLowerCase().includes(this.filterText.toLowerCase()) ||
        line.level.toLowerCase().includes(this.filterText.toLowerCase());

      // Level filters - if any level filter is active, show only matching levels
      const hasActiveLevelFilter = this.showErrors || this.showWarnings || this.showInfo || this.showDebug;
      
      let levelMatch = true;
      if (hasActiveLevelFilter) {
        levelMatch = (this.showErrors && line.level === 'ERROR') ||
                    (this.showWarnings && line.level === 'WARN') ||
                    (this.showInfo && line.level === 'INFO') ||
                    (this.showDebug && line.level === 'DEBUG');
      }

      return textMatch && levelMatch;
    });
  }

  toggleFilter(level: string) {
    switch (level) {
      case 'error':
        this.showErrors = !this.showErrors;
        break;
      case 'warning':
        this.showWarnings = !this.showWarnings;
        break;
      case 'info':
        this.showInfo = !this.showInfo;
        break;
      case 'debug':
        this.showDebug = !this.showDebug;
        break;
    }
    this.applyFilter();
  }

  clearFilters() {
    this.filterText = '';
    this.showErrors = false;
    this.showWarnings = false;
    this.showInfo = false;
    this.showDebug = false;
    this.applyFilter();
  }

  clearLogs() {
    this.logs = '';
    this.logLines = [];
    this.filteredLogs = [];
    this.logStats = null;
  }

  downloadLogs() {
    if (!this.logs) return;

    const blob = new Blob([this.logs], { type: 'text/plain' });
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `container-${this.containerId.slice(0, 12)}-logs.txt`;
    link.click();
    window.URL.revokeObjectURL(url);
  }

  getStatusClass(status: string): string {
    switch (status.toLowerCase()) {
      case 'running':
        return 'status-running';
      case 'exited':
      case 'stopped':
        return 'status-stopped';
      case 'paused':
        return 'status-paused';
      default:
        return 'status-unknown';
    }
  }

  getLogLevelClass(line: LogLine): string {
    switch (line.level) {
      case 'ERROR':
        return 'error';
      case 'WARN':
        return 'warning';
      case 'INFO':
        return 'info';
      case 'DEBUG':
        return 'debug';
      default:
        return '';
    }
  }

  // IDE Integration Methods
  private loadViewerSettings(): void {
    const ideSettings = localStorage.getItem('setudock-ide-settings');
    if (ideSettings) {
      this.ideSettings = JSON.parse(ideSettings);
      this.decompileEnabled = this.ideSettings?.enabled && this.ideSettings?.clickToOpen;
    }
  }

  openDecompileViewer(logMessage: string): void {
    if (!this.decompileEnabled) {
      this.showSnackBar('Decompile viewer is disabled. Enable it in Settings.', 'warning');
      return;
    }

    const location = this.extractFileLocation(logMessage);
    if (!location) {
      this.showSnackBar('No file path found in this log message', 'info');
      return;
    }

    if (!this.containerId) {
      this.showSnackBar('No container selected for decompile', 'warning');
      return;
    }

    this.decompileService.decompile(this.containerId, location.path).subscribe({
      next: (response) => {
        if (!response.success) {
          this.showSnackBar(response.message || 'Failed to decompile file', 'error');
          return;
        }

        this.dialog.open(DecompileViewerComponent, {
          width: '80vw',
          maxWidth: '1200px',
          data: {
            path: response.path,
            content: response.content,
            lineNumber: location.lineNumber,
            mode: response.mode
          }
        });
      },
      error: (error) => {
        this.showSnackBar(`Error decompiling file: ${error.message}`, 'error');
      }
    });
  }

  private extractFileLocation(message: string): { path: string; lineNumber?: number } | null {
    const patterns = [
      /([A-Za-z]:[\\\/][^\s:]+?\.(?:java|class|ts|js|py|go|rs|cpp|c|h|hpp|cs|php|rb)):(\d+)/i,
      /([\/][^\s:]+?\.(?:java|class|ts|js|py|go|rs|cpp|c|h|hpp|cs|php|rb)):(\d+)/i,
      /\(([^()]+?\.(?:java|class)):(\d+)\)/i
    ];

    for (const pattern of patterns) {
      const match = message.match(pattern);
      if (match && match[1]) {
        return {
          path: match[1],
          lineNumber: match[2] ? Number(match[2]) : undefined
        };
      }
    }

    return null;
  }

  private showSnackBar(message: string, type: 'success' | 'error' | 'warning' | 'info'): void {
    this.snackBar.open(message, 'Close', {
      duration: 3000,
      panelClass: [`snackbar-${type}`],
      horizontalPosition: 'right',
      verticalPosition: 'top'
    });
  }
}


