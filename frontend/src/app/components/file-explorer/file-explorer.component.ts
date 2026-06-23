import { Component, OnInit, Input, OnChanges, SimpleChanges, ViewChild, ElementRef } from '@angular/core';
import { FileExplorerService } from '../../services/file-explorer.service';
import { FileEntry, FileContent } from '../../models/file.model';
import { DockerService } from '../../services/docker.service';
import { Container } from '../../models/container.model';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatMenuTrigger } from '@angular/material/menu';

@Component({
  selector: 'app-file-explorer',
  templateUrl: './file-explorer.component.html',
  styleUrls: ['./file-explorer.component.css']
})
export class FileExplorerComponent implements OnInit, OnChanges {
  @Input() containerId = '';
  @ViewChild('fileInput') fileInput!: ElementRef<HTMLInputElement>;
  @ViewChild('contextMenu') contextMenu!: MatMenuTrigger;

  // Navigation
  path = '/';
  breadcrumbs: string[] = [];
  pathHistory: string[] = [];
  historyIndex = -1;

  // File system
  entries: FileEntry[] = [];
  selectedEntry: FileEntry | null = null;
  selectedEntries: Set<string> = new Set();
  
  // File content
  fileContent = '';
  currentFile: FileEntry | null = null;
  isEditing = false;
  editedContent = '';
  fileLanguage = '';

  // UI State
  loading = false;
  containers: Container[] = [];
  viewMode: 'grid' | 'list' = 'list';
  showProperties = false;
  showHidden = false;

  // Context menu
  contextMenuX = 0;
  contextMenuY = 0;
  contextMenuVisible = false;

  constructor(
    public files: FileExplorerService, 
    private dockerService: DockerService,
    private dialog: MatDialog,
    private snackBar: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.dockerService.containers$.subscribe(cs => {
      this.containers = cs;
      // If embedded in container details, preselect from URL param
      const id = location.pathname.split('/').pop();
      if (id && !this.containerId) {
        this.containerId = id;
        this.list();
      }
    });
    if (this.containerId) {
      this.list();
    }
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['containerId'] && this.containerId) {
      this.resetToRoot();
      this.list();
    }
  }

  resetToRoot() {
    this.path = '/';
    this.breadcrumbs = ['/'];
    this.pathHistory = ['/'];
    this.historyIndex = 0;
    this.fileContent = '';
    this.currentFile = null;
    this.selectedEntry = null;
    this.selectedEntries.clear();
    this.isEditing = false;
  }

  list() {
    if (!this.containerId) { 
      this.entries = []; 
      this.loading = false;
      return; 
    }
    
    console.log(' Listing directory:', this.path, 'for container:', this.containerId);
    this.loading = true;
    this.files.listDirectory(this.containerId, this.path).subscribe({
      next: (es) => {
        console.log(' Received entries:', es);
        // Sort entries: directories first, then files, both alphabetically
        this.entries = (es || []).sort((a, b) => {
          if (a.directory && !b.directory) return -1;
          if (!a.directory && b.directory) return 1;
          return a.name.localeCompare(b.name);
        });
        console.log(' Sorted entries:', this.entries);
        this.updateBreadcrumbs();
        this.loading = false;
      },
      error: (error) => {
        console.error(' Error listing directory:', error);
        this.entries = [];
        this.loading = false;
        this.snackBar.open('Failed to load directory: ' + error.message, 'Close', { duration: 5000 });
      }
    });
  }

  updateBreadcrumbs() {
    if (this.path === '/') {
      this.breadcrumbs = ['/'];
    } else {
      this.breadcrumbs = this.path.split('/').filter(Boolean);
      this.breadcrumbs.unshift('/');
    }
  }

  navigateToBreadcrumb(index: number) {
    if (index === 0) {
      this.navigateToPath('/');
    } else {
      const newPath = '/' + this.breadcrumbs.slice(1, index + 1).join('/');
      this.navigateToPath(newPath);
    }
  }

  navigateToPath(newPath: string) {
    if (newPath === this.path) return;
    
    console.log(' Navigating from', this.path, 'to', newPath);
    
    // Add to history
    if (this.historyIndex < this.pathHistory.length - 1) {
      this.pathHistory = this.pathHistory.slice(0, this.historyIndex + 1);
    }
    this.pathHistory.push(newPath);
    this.historyIndex = this.pathHistory.length - 1;
    
    this.path = newPath;
    this.selectedEntry = null;
    this.selectedEntries.clear();
    this.fileContent = '';
    this.currentFile = null;
    this.isEditing = false;
    this.list();
  }

  onEntryClick(entry: FileEntry, event?: MouseEvent) {
    // Handle multi-selection with Ctrl/Cmd
    if (event?.ctrlKey || event?.metaKey) {
      this.toggleSelection(entry);
      return;
    }

    // Handle shift-click for range selection
    if (event?.shiftKey && this.selectedEntry) {
      this.selectRange(this.selectedEntry, entry);
      return;
    }

    // Single selection
    this.selectedEntry = entry;
    this.selectedEntries.clear();
    this.selectedEntries.add(entry.path);

    if (entry.directory) {
      console.log(' Clicking on directory:', entry.name, 'path:', entry.path);
      this.navigateToPath(entry.path);
    } else {
      console.log(' Clicking on file:', entry.name);
      this.openFile(entry);
    }
  }

  onEntryDoubleClick(entry: FileEntry) {
    if (entry.directory) {
      this.navigateToPath(entry.path);
    } else {
      this.openFile(entry);
    }
  }

  toggleSelection(entry: FileEntry) {
    if (this.selectedEntries.has(entry.path)) {
      this.selectedEntries.delete(entry.path);
    } else {
      this.selectedEntries.add(entry.path);
    }
    this.selectedEntry = entry;
  }

  selectRange(start: FileEntry, end: FileEntry) {
    const startIndex = this.entries.findIndex(e => e.path === start.path);
    const endIndex = this.entries.findIndex(e => e.path === end.path);
    
    if (startIndex === -1 || endIndex === -1) return;
    
    const min = Math.min(startIndex, endIndex);
    const max = Math.max(startIndex, endIndex);
    
    for (let i = min; i <= max; i++) {
      this.selectedEntries.add(this.entries[i].path);
    }
  }

  openFile(entry: FileEntry) {
    if (entry.directory) return;
    
    this.loading = true;
    this.currentFile = entry;
    this.fileLanguage = this.files.getFileLanguage(entry.path);
    
    this.files.readFile(this.containerId, entry.path).subscribe({
      next: (res) => {
        this.fileContent = res?.content || '';
        this.editedContent = this.fileContent;
        this.loading = false;
      },
      error: (error) => {
        console.error('Error reading file:', error);
        this.fileContent = 'Error reading file: ' + error.message;
        this.loading = false;
      }
    });
  }

  onContainerChange() {
    this.resetToRoot();
    this.list();
  }

  back() {
    if (this.historyIndex > 0) {
      this.historyIndex--;
      this.path = this.pathHistory[this.historyIndex];
      this.updateBreadcrumbs();
      this.selectedEntry = null;
      this.selectedEntries.clear();
      this.fileContent = '';
      this.currentFile = null;
      this.isEditing = false;
      this.list();
    }
  }

  forward() {
    if (this.historyIndex < this.pathHistory.length - 1) {
      this.historyIndex++;
      this.path = this.pathHistory[this.historyIndex];
      this.updateBreadcrumbs();
      this.selectedEntry = null;
      this.selectedEntries.clear();
      this.fileContent = '';
      this.currentFile = null;
      this.isEditing = false;
      this.list();
    }
  }

  up() {
    if (this.path === '/' || !this.path) return;
    const parent = this.path.replace(/\/+$/, '').split('/');
    parent.pop();
    const newPath = parent.length ? parent.join('/') : '/';
    this.navigateToPath(newPath);
  }

  refresh() {
    this.list();
  }

  toggleViewMode() {
    this.viewMode = this.viewMode === 'grid' ? 'list' : 'grid';
  }

  toggleHidden() {
    this.showHidden = !this.showHidden;
    this.list();
  }

  // Context Menu
  onRightClick(event: MouseEvent, entry?: FileEntry) {
    event.preventDefault();
    event.stopPropagation();
    
    if (entry) {
      this.selectedEntry = entry;
      this.selectedEntries.clear();
      this.selectedEntries.add(entry.path);
    }
    
    this.contextMenuX = event.clientX;
    this.contextMenuY = event.clientY;
    this.contextMenuVisible = true;
    
    // Close context menu after a short delay if not clicked
    setTimeout(() => {
      if (this.contextMenuVisible) {
        this.contextMenuVisible = false;
      }
    }, 5000);
  }

  hideContextMenu() {
    this.contextMenuVisible = false;
  }

  // File Operations
  uploadFile() {
    this.fileInput.nativeElement.click();
  }

  onFileSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    if (input.files && input.files.length > 0) {
      const file = input.files[0];
      this.files.uploadFile(this.containerId, this.path, file).subscribe({
        next: () => {
          this.snackBar.open('File uploaded successfully', 'Close', { duration: 3000 });
          this.refresh();
        },
        error: (error) => {
          this.snackBar.open('Failed to upload file: ' + error.message, 'Close', { duration: 5000 });
        }
      });
    }
  }

  downloadFile(entry: FileEntry) {
    this.files.downloadFile(this.containerId, entry.path).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = entry.name;
        link.click();
        window.URL.revokeObjectURL(url);
        this.snackBar.open('File downloaded successfully', 'Close', { duration: 3000 });
      },
      error: (error) => {
        this.snackBar.open('Failed to download file: ' + error.message, 'Close', { duration: 5000 });
      }
    });
  }

  deleteFile(entry: FileEntry) {
    if (confirm(`Are you sure you want to delete ${entry.name}?`)) {
      this.files.deleteFile(this.containerId, entry.path).subscribe({
        next: () => {
          this.snackBar.open('File deleted successfully', 'Close', { duration: 3000 });
          this.refresh();
          if (this.currentFile?.path === entry.path) {
            this.fileContent = '';
            this.currentFile = null;
          }
        },
        error: (error) => {
          this.snackBar.open('Failed to delete file: ' + error.message, 'Close', { duration: 5000 });
        }
      });
    }
  }

  createFolder() {
    const name = prompt('Enter folder name:');
    if (name && name.trim()) {
      const newPath = this.path === '/' ? `/${name}` : `${this.path}/${name}`;
      this.files.createDirectory(this.containerId, newPath).subscribe({
        next: () => {
          this.snackBar.open('Folder created successfully', 'Close', { duration: 3000 });
          this.refresh();
        },
        error: (error) => {
          this.snackBar.open('Failed to create folder: ' + error.message, 'Close', { duration: 5000 });
        }
      });
    }
  }

  // File Editing
  startEditing() {
    if (this.currentFile && this.files.isEditable(this.currentFile.path)) {
      this.isEditing = true;
      this.editedContent = this.fileContent;
    }
  }

  saveFile() {
    if (!this.currentFile) return;
    
    this.files.writeFile(this.containerId, this.currentFile.path, this.editedContent).subscribe({
      next: () => {
        this.fileContent = this.editedContent;
        this.isEditing = false;
        this.snackBar.open('File saved successfully', 'Close', { duration: 3000 });
      },
      error: (error) => {
        this.snackBar.open('Failed to save file: ' + error.message, 'Close', { duration: 5000 });
      }
    });
  }

  cancelEditing() {
    this.isEditing = false;
    this.editedContent = this.fileContent;
  }

  // Properties
  toggleProperties() {
    this.showProperties = !this.showProperties;
  }

  // Utility methods
  getFileIcon(entry: FileEntry): string {
    if (entry.directory) return 'folder';
    
    const ext = entry.name.split('.').pop()?.toLowerCase();
    const iconMap: { [key: string]: string } = {
      'txt': 'description',
      'md': 'description',
      'js': 'javascript',
      'ts': 'javascript',
      'html': 'html',
      'css': 'css',
      'json': 'code',
      'xml': 'code',
      'yaml': 'code',
      'yml': 'code',
      'py': 'code',
      'java': 'code',
      'cpp': 'code',
      'c': 'code',
      'php': 'code',
      'rb': 'code',
      'go': 'code',
      'rs': 'code',
      'sql': 'storage',
      'zip': 'archive',
      'tar': 'archive',
      'gz': 'archive',
      'jpg': 'image',
      'jpeg': 'image',
      'png': 'image',
      'gif': 'image',
      'svg': 'image',
      'pdf': 'picture_as_pdf',
      'doc': 'description',
      'docx': 'description',
      'xls': 'table_chart',
      'xlsx': 'table_chart',
      'ppt': 'slideshow',
      'pptx': 'slideshow'
    };
    return iconMap[ext || ''] || 'insert_drive_file';
  }

  formatFileSize(size?: number): string {
    if (!size) return '';
    const units = ['B', 'KB', 'MB', 'GB'];
    let unitIndex = 0;
    let fileSize = size;
    
    while (fileSize >= 1024 && unitIndex < units.length - 1) {
      fileSize /= 1024;
      unitIndex++;
    }
    
    return `${fileSize.toFixed(1)} ${units[unitIndex]}`;
  }

  formatDate(date?: string): string {
    if (!date) return '';
    return new Date(date).toLocaleString();
  }

  // Utility methods for template
  trackByPath(index: number, entry: FileEntry): string {
    return entry.path;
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
}


