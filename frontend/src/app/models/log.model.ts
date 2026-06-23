export interface LogLine {
  lineNumber: number;
  content: string;
  timestamp?: string;
  level: 'INFO' | 'WARN' | 'ERROR' | 'DEBUG';
  containerId: string;
  source?: string;
}

export interface LogFilter {
  containerId?: string;
  level?: string[];
  searchText?: string;
  startTime?: Date;
  endTime?: Date;
  limit?: number;
}

export interface IDELink {
  ide: 'vscode' | 'intellij' | 'cursor' | 'sublime';
  filePath: string;
  lineNumber: number;
  column?: number;
}

export interface LogContext {
  containerId: string;
  filePath?: string;
  lineNumber?: number;
  errorMessage?: string;
}
