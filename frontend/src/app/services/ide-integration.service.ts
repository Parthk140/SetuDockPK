import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { IDELink } from '../models/log.model';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class IDEIntegrationService {
  private apiUrl = environment.apiUrl;

  constructor(private http: HttpClient) { }

  // Open file in IDE
  openInIDE(ide: string, filePath: string, lineNumber: number, column?: number): Observable<any> {
    const link: IDELink = {
      ide: ide as 'vscode' | 'intellij' | 'cursor' | 'sublime',
      filePath,
      lineNumber,
      column
    };
    return this.http.post(`${this.apiUrl}/ide/open`, link);
  }

  // Get available IDEs
  getAvailableIDEs(): Observable<string[]> {
    return this.http.get<string[]>(`${this.apiUrl}/ide/available`);
  }

  // Configure IDE path
  configureIDE(ide: string, path: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/configure`, { ide, path });
  }

  // Get IDE configuration
  getIDEConfig(): Observable<{ [key: string]: string }> {
    return this.http.get<{ [key: string]: string }>(`${this.apiUrl}/ide/config`);
  }

  // Test IDE connection
  testIDEConnection(ide: string): Observable<any> {
    return this.http.get(`${this.apiUrl}/ide/test/${ide}`);
  }

  // Open file in default IDE
  openInDefaultIDE(filePath: string, lineNumber: number): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/open-default`, { filePath, lineNumber });
  }

  // Get IDE protocol handlers
  getIDEProtocols(): Observable<{ [key: string]: string }> {
    return this.http.get<{ [key: string]: string }>(`${this.apiUrl}/ide/protocols`);
  }

  // Register IDE protocol handler
  registerProtocolHandler(ide: string, protocol: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/register-protocol`, { ide, protocol });
  }

  // Open multiple files in IDE
  openMultipleFiles(ide: string, files: Array<{ path: string, line?: number }>): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/open-multiple`, { ide, files });
  }

  // Get recent files for IDE
  getRecentFiles(ide: string): Observable<string[]> {
    return this.http.get<string[]>(`${this.apiUrl}/ide/recent/${ide}`);
  }

  // Clear recent files
  clearRecentFiles(ide: string): Observable<any> {
    return this.http.delete(`${this.apiUrl}/ide/recent/${ide}`);
  }

  // Get IDE workspace info
  getWorkspaceInfo(ide: string): Observable<any> {
    return this.http.get(`${this.apiUrl}/ide/workspace/${ide}`);
  }

  // Open terminal in IDE
  openTerminal(ide: string, workingDirectory?: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/terminal`, { ide, workingDirectory });
  }

  // Execute command in IDE
  executeCommand(ide: string, command: string, args?: string[]): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/execute`, { ide, command, args });
  }

  // Get IDE status
  getIDEStatus(ide: string): Observable<any> {
    return this.http.get(`${this.apiUrl}/ide/status/${ide}`);
  }

  // Restart IDE
  restartIDE(ide: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/restart/${ide}`, {});
  }

  // Get IDE logs
  getIDELogs(ide: string): Observable<any> {
    return this.http.get(`${this.apiUrl}/ide/logs/${ide}`);
  }

  // Set default IDE
  setDefaultIDE(ide: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/ide/default`, { ide });
  }

  // Get default IDE
  getDefaultIDE(): Observable<string> {
    return this.http.get(`${this.apiUrl}/ide/default`, { responseType: 'text' });
  }
}
