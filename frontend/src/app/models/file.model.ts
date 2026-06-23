export interface FileEntry {
  name: string;
  path: string;
  directory: boolean;
  size?: number;
  modified?: string;
  permissions?: string;
}

export interface FileContent {
  path: string;
  content: string;
  language?: string;
  editable: boolean;
}

export interface FileUpload {
  containerId: string;
  directory: string;
  file: File;
}

export interface FileExport {
  containerId: string;
  files: string[];
  format: 'zip' | 'tar';
}
