export interface AIRequest {
  prompt: string;
  context?: string;
  containerId?: string;
  filePath?: string;
  lineNumber?: number;
  errorMessage?: string;
}

export interface AIResponse {
  suggestion: string;
  explanation?: string;
  code?: string;
  confidence: number;
  source?: string;
}

export interface AISuggestion {
  id: string;
  type: 'error_fix' | 'optimization' | 'security' | 'best_practice';
  title: string;
  description: string;
  code?: string;
  confidence: number;
  applied: boolean;
}

export interface AIConfig {
  provider: 'openai' | 'mock' | 'custom';
  apiKey?: string;
  model?: string;
  enabled: boolean;
}
