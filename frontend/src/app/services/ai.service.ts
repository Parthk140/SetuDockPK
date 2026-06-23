import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject } from 'rxjs';
import { AIRequest, AIResponse, AISuggestion, AIConfig } from '../models/ai.model';
import { ConfigurationService } from './configuration.service';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class AIService {
  private apiUrl = environment.apiUrl;
  private configSubject = new BehaviorSubject<AIConfig>({
    provider: 'mock',
    enabled: true
  });

  constructor(
    private http: HttpClient,
    private configService: ConfigurationService
  ) {
    this.loadConfig();
  }

  // Get AI config as observable
  get config$(): Observable<AIConfig> {
    return this.configSubject.asObservable();
  }

  // Get current config
  get config(): AIConfig {
    return this.configSubject.value;
  }

  // Check if AI is enabled
  get isEnabled(): boolean {
    return this.configService.aiConfig.enabled;
  }

  // Send AI prompt
  sendPrompt(request: AIRequest): Observable<AIResponse> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    return this.http.post<AIResponse>(`${this.apiUrl}/ai/prompt`, request);
  }

  // Get AI suggestions for error
  getErrorSuggestions(errorMessage: string, context?: string): Observable<AISuggestion[]> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Fix this error: ${errorMessage}`,
      context,
      errorMessage
    };
    return this.http.post<AISuggestion[]>(`${this.apiUrl}/ai/suggestions`, request);
  }

  // Get optimization suggestions
  getOptimizationSuggestions(code: string, language: string): Observable<AISuggestion[]> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Optimize this ${language} code for better performance and readability`,
      context: code
    };
    return this.http.post<AISuggestion[]>(`${this.apiUrl}/ai/optimize`, request);
  }

  // Get security suggestions
  getSecuritySuggestions(code: string, language: string): Observable<AISuggestion[]> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Analyze this ${language} code for security vulnerabilities and suggest fixes`,
      context: code
    };
    return this.http.post<AISuggestion[]>(`${this.apiUrl}/ai/security`, request);
  }

  // Apply AI suggestion
  applySuggestion(suggestionId: string): Observable<any> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    return this.http.post(`${this.apiUrl}/ai/suggestions/${suggestionId}/apply`, {});
  }

  // Update AI configuration
  updateConfig(config: AIConfig): Observable<any> {
    // Update the configuration service
    this.configService.updateAIConfig(config);
    
    // Also update the local config subject
    this.configSubject.next(config);
    
    // Return a success observable
    return new Observable(observer => {
      observer.next({ success: true });
      observer.complete();
    });
  }

  // Test AI connection
  testConnection(): Observable<any> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    return this.http.get(`${this.apiUrl}/ai/test`);
  }

  // Get available AI providers
  getProviders(): Observable<string[]> {
    return this.http.get<string[]>(`${this.apiUrl}/ai/providers`);
  }

  // Generate code documentation
  generateDocumentation(code: string, language: string): Observable<AIResponse> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Generate comprehensive documentation for this ${language} code`,
      context: code
    };
    return this.http.post<AIResponse>(`${this.apiUrl}/ai/document`, request);
  }

  // Explain code
  explainCode(code: string, language: string): Observable<AIResponse> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Explain this ${language} code in detail`,
      context: code
    };
    return this.http.post<AIResponse>(`${this.apiUrl}/ai/explain`, request);
  }

  // Suggest tests
  suggestTests(code: string, language: string): Observable<AIResponse> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Generate unit tests for this ${language} code`,
      context: code
    };
    return this.http.post<AIResponse>(`${this.apiUrl}/ai/tests`, request);
  }

  // Refactor code
  refactorCode(code: string, language: string, goal: string): Observable<AIResponse> {
    if (!this.isEnabled) {
      return new Observable(observer => {
        observer.error(new Error('AI service is disabled'));
      });
    }
    
    const request: AIRequest = {
      prompt: `Refactor this ${language} code to ${goal}`,
      context: code
    };
    return this.http.post<AIResponse>(`${this.apiUrl}/ai/refactor`, request);
  }

  // Private method to load configuration
  private loadConfig(): void {
    // Subscribe to configuration changes
    this.configService.configuration$.subscribe(config => {
      const aiConfig: AIConfig = {
        provider: config.ai.provider,
        apiKey: config.ai.apiKey,
        model: config.ai.model,
        enabled: config.ai.enabled
      };
      this.configSubject.next(aiConfig);
    });
  }
}
