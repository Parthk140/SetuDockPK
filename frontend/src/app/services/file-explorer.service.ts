import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { FileEntry, FileContent, FileUpload, FileExport } from '../models/file.model';

@Injectable({
  providedIn: 'root'
})
export class FileExplorerService {
  private apiUrl = '/api';

  constructor(private http: HttpClient) { }

  // List directory contents
  listDirectory(containerId: string, path: string): Observable<FileEntry[]> {
    const params = new HttpParams()
      .set('containerId', containerId)
      .set('path', path);
    return this.http.get<FileEntry[]>(`${this.apiUrl}/files/list`, { params });
  }

  // Read file content
  readFile(containerId: string, path: string): Observable<FileContent> {
    const params = new HttpParams()
      .set('containerId', containerId)
      .set('path', path);
    return this.http.get<FileContent>(`${this.apiUrl}/files/read`, { params });
  }

  // Write file content
  writeFile(containerId: string, path: string, content: string): Observable<any> {
    const body = {
      containerId,
      path,
      content
    };
    return this.http.post(`${this.apiUrl}/files/write`, body);
  }

  // Upload file
  uploadFile(containerId: string, directory: string, file: File): Observable<any> {
    const formData = new FormData();
    formData.append('containerId', containerId);
    formData.append('directory', directory);
    formData.append('file', file);
    return this.http.post(`${this.apiUrl}/files/upload`, formData);
  }

  // Download file
  downloadFile(containerId: string, path: string): Observable<Blob> {
    const params = new HttpParams()
      .set('containerId', containerId)
      .set('path', path);
    return this.http.get(`${this.apiUrl}/files/download`, { 
      params, 
      responseType: 'blob' 
    });
  }

  // Create directory
  createDirectory(containerId: string, path: string): Observable<any> {
    const body = {
      containerId,
      path
    };
    return this.http.post(`${this.apiUrl}/files/mkdir`, body);
  }

  // Delete file or directory
  deleteFile(containerId: string, path: string): Observable<any> {
    const params = new HttpParams()
      .set('containerId', containerId)
      .set('path', path);
    return this.http.delete(`${this.apiUrl}/files/delete`, { params });
  }

  // Rename file or directory
  renameFile(containerId: string, oldPath: string, newPath: string): Observable<any> {
    const body = {
      containerId,
      oldPath,
      newPath
    };
    return this.http.post(`${this.apiUrl}/files/rename`, body);
  }

  // Copy file or directory
  copyFile(containerId: string, sourcePath: string, destPath: string): Observable<any> {
    const body = {
      containerId,
      sourcePath,
      destPath
    };
    return this.http.post(`${this.apiUrl}/files/copy`, body);
  }

  // Export files
  exportFiles(containerId: string, files: string[], format: 'zip' | 'tar'): Observable<Blob> {
    const body = {
      containerId,
      files,
      format
    };
    return this.http.post(`${this.apiUrl}/files/export`, body, { 
      responseType: 'blob' 
    });
  }

  // Import files
  importFiles(containerId: string, directory: string, file: File): Observable<any> {
    const formData = new FormData();
    formData.append('containerId', containerId);
    formData.append('directory', directory);
    formData.append('archive', file);
    return this.http.post(`${this.apiUrl}/files/import`, formData);
  }

  // Check if file is editable
  isEditable(path: string): boolean {
    const editableExtensions = [
      'txt', 'java', 'js', 'json', 'conf', 'xml', 'yaml', 'yml', 'properties',
      'md', 'sh', 'py', 'html', 'css', 'log', 'ts', 'tsx', 'jsx', 'vue', 'php',
      'rb', 'go', 'rs', 'cpp', 'c', 'h', 'hpp', 'cs', 'fs', 'vb', 'sql'
    ];
    const extension = path.split('.').pop()?.toLowerCase();
    return editableExtensions.includes(extension || '');
  }

  // Get file language for syntax highlighting
  getFileLanguage(path: string): string {
    const extension = path.split('.').pop()?.toLowerCase();
    const languageMap: { [key: string]: string } = {
      'js': 'javascript',
      'ts': 'typescript',
      'jsx': 'javascript',
      'tsx': 'typescript',
      'html': 'html',
      'css': 'css',
      'scss': 'scss',
      'java': 'java',
      'py': 'python',
      'php': 'php',
      'rb': 'ruby',
      'go': 'go',
      'rs': 'rust',
      'cpp': 'cpp',
      'c': 'c',
      'h': 'cpp',
      'hpp': 'cpp',
      'cs': 'csharp',
      'fs': 'fsharp',
      'vb': 'vb',
      'sql': 'sql',
      'json': 'json',
      'xml': 'xml',
      'yaml': 'yaml',
      'yml': 'yaml',
      'md': 'markdown',
      'sh': 'shell',
      'log': 'log',
      'txt': 'plaintext'
    };
    return languageMap[extension || ''] || 'plaintext';
  }
}
