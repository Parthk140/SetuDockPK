import { Injectable } from '@angular/core';
import { apiHeaders } from './api-token';
import { BehaviorSubject, Observable } from 'rxjs';

export interface SetupStatus {
  isFirstTime: boolean;
  dockerConfigured: boolean;
  dontAskAgain: boolean;
}

@Injectable({
  providedIn: 'root'
})
export class SetupService {
  private readonly SETUP_KEY = 'setudockpk_setup_status';
  private readonly DONT_ASK_KEY = 'setudockpk_dont_ask_again';
  
  private setupStatusSubject = new BehaviorSubject<SetupStatus>(this.getDefaultStatus());
  public setupStatus$ = this.setupStatusSubject.asObservable();

  constructor() {
    console.log(' SetupService initialized');
    this.loadSetupStatus();
  }

  private getDefaultStatus(): SetupStatus {
    return {
      isFirstTime: true,
      dockerConfigured: false,
      dontAskAgain: false
    };
  }

  private loadSetupStatus(): void {
    try {
      const setupData = localStorage.getItem(this.SETUP_KEY);
      const dontAskAgain = localStorage.getItem(this.DONT_ASK_KEY) === 'true';
      
      if (setupData) {
        const status = JSON.parse(setupData);
        status.dontAskAgain = dontAskAgain;
        console.log(' Loaded setup status:', status);
        this.setupStatusSubject.next(status);
      } else {
        console.log(' No setup status found, using defaults');
        const defaultStatus = this.getDefaultStatus();
        defaultStatus.dontAskAgain = dontAskAgain;
        this.setupStatusSubject.next(defaultStatus);
      }
    } catch (error) {
      console.error(' Error loading setup status:', error);
      this.setupStatusSubject.next(this.getDefaultStatus());
    }
  }

  public needsFirstTimeSetup(): boolean {
    const status = this.setupStatusSubject.value;
    console.log(' Checking if first-time setup needed:', status);
    
    // Show setup if it's first time OR if Docker is not configured AND user hasn't checked "don't ask again"
    return status.isFirstTime || (!status.dockerConfigured && !status.dontAskAgain);
  }

  public checkSystemSetupRequired(): Promise<boolean> {
    return new Promise((resolve) => {
      // Check backend to see if setup is actually required
      fetch('/api/docker/system-info', { headers: apiHeaders() })
        .then(response => {
          if (!response.ok) {
            throw new Error(`HTTP ${response.status}: ${response.statusText}`);
          }
          return response.json();
        })
        .then(data => {
          console.log('🔍 SetupService: Backend system info:', data);
          const setupRequired = data.setupRequired === true;
          console.log('📊 SetupService: Setup required from backend:', setupRequired);
          resolve(setupRequired);
        })
        .catch(error => {
          console.error('❌ SetupService: Error checking system info:', error);
          // If backend check fails, assume setup is required
          console.log('⚠️ SetupService: Backend check failed, assuming setup required');
          resolve(true);
        });
    });
  }

  public markSetupComplete(): void {
    console.log(' Marking setup as complete');
    const currentStatus = this.setupStatusSubject.value;
    const newStatus: SetupStatus = {
      ...currentStatus,
      isFirstTime: false,
      dockerConfigured: true
    };
    
    this.saveSetupStatus(newStatus);
    this.setupStatusSubject.next(newStatus);
  }

  public setDontAskAgain(dontAsk: boolean): void {
    console.log('🔒 Setting "don\'t ask again" to:', dontAsk);
    localStorage.setItem(this.DONT_ASK_KEY, dontAsk.toString());
    
    const currentStatus = this.setupStatusSubject.value;
    const newStatus: SetupStatus = {
      ...currentStatus,
      dontAskAgain: dontAsk
    };
    
    this.saveSetupStatus(newStatus);
    this.setupStatusSubject.next(newStatus);
  }

  public resetSetup(): void {
    console.log(' Resetting setup status');
    localStorage.removeItem(this.SETUP_KEY);
    localStorage.removeItem(this.DONT_ASK_KEY);
    this.setupStatusSubject.next(this.getDefaultStatus());
  }

  private saveSetupStatus(status: SetupStatus): void {
    try {
      localStorage.setItem(this.SETUP_KEY, JSON.stringify(status));
      console.log('💾 Saved setup status:', status);
    } catch (error) {
      console.error(' Error saving setup status:', error);
    }
  }

  public getCurrentStatus(): SetupStatus {
    return this.setupStatusSubject.value;
  }
}
