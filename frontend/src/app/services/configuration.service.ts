import { Injectable } from '@angular/core';
import { BehaviorSubject, Observable } from 'rxjs';

export interface UserConfiguration {
  ai: {
    enabled: boolean;
    provider: 'openai' | 'mock' | 'custom';
    apiKey?: string;
    model?: string;
    showConfigurationDialog: boolean;
  };
  theme: 'light' | 'dark' | 'auto';
  notifications: boolean;
  autoSave: boolean;
}

@Injectable({
  providedIn: 'root'
})
export class ConfigurationService {
  private readonly CONFIG_KEY = 'setudock_user_config';
  private readonly DEFAULT_CONFIG: UserConfiguration = {
    ai: {
      enabled: true,
      provider: 'mock',
      apiKey: '',
      model: 'gpt-3.5-turbo',
      showConfigurationDialog: true // Show on first use, but user can skip
    },
    theme: 'auto',
    notifications: true,
    autoSave: true
  };

  private configSubject = new BehaviorSubject<UserConfiguration>(this.DEFAULT_CONFIG);

  constructor() {
    this.loadConfiguration();
  }

  get configuration$(): Observable<UserConfiguration> {
    return this.configSubject.asObservable();
  }

  get configuration(): UserConfiguration {
    return this.configSubject.value;
  }

  get aiConfig() {
    return this.configSubject.value.ai;
  }

  updateConfiguration(updates: Partial<UserConfiguration>): void {
    const currentConfig = this.configSubject.value;
    const newConfig = { ...currentConfig, ...updates };
    
    this.configSubject.next(newConfig);
    this.saveConfiguration(newConfig);
  }

  updateAIConfig(aiUpdates: Partial<UserConfiguration['ai']>): void {
    const currentConfig = this.configSubject.value;
    const newAIConfig = { ...currentConfig.ai, ...aiUpdates };
    const newConfig = { ...currentConfig, ai: newAIConfig };
    
    this.configSubject.next(newConfig);
    this.saveConfiguration(newConfig);
  }



  resetToDefaults(): void {
    this.configSubject.next(this.DEFAULT_CONFIG);
    this.saveConfiguration(this.DEFAULT_CONFIG);
  }

  // Check if this is the first time the app is being used
  isFirstTimeUse(): boolean {
    const stored = localStorage.getItem(this.CONFIG_KEY);
    return !stored;
  }

  // Mark that the user has seen the configuration dialog
  markConfigurationSeen(): void {
    this.updateAIConfig({ showConfigurationDialog: false });
  }

  private loadConfiguration(): void {
    try {
      const stored = localStorage.getItem(this.CONFIG_KEY);
      if (stored) {
        const parsed = JSON.parse(stored);
        // Merge with defaults to ensure all properties exist
        const merged = this.mergeWithDefaults(parsed);
        this.configSubject.next(merged);
      } else {
        // First time use - show configuration dialog
        this.configSubject.next(this.DEFAULT_CONFIG);
      }
    } catch (error) {
      console.error('Error loading configuration:', error);
      this.configSubject.next(this.DEFAULT_CONFIG);
    }
  }

  private saveConfiguration(config: UserConfiguration): void {
    try {
      localStorage.setItem(this.CONFIG_KEY, JSON.stringify(config));
    } catch (error) {
      console.error('Error saving configuration:', error);
    }
  }

  private mergeWithDefaults(stored: any): UserConfiguration {
    return {
      ...this.DEFAULT_CONFIG,
      ...stored,
      ai: {
        ...this.DEFAULT_CONFIG.ai,
        ...stored.ai
      }
    };
  }


}
