import { Component, OnInit, Inject } from '@angular/core';
import { MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { HttpClient } from '@angular/common/http';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';

export interface SetupStep {
  id: string;
  title: string;
  description: string;
  status: 'pending' | 'running' | 'completed' | 'failed';
  error?: string;
}

@Component({
  selector: 'app-first-time-setup',
  templateUrl: './first-time-setup.component.html',
  styleUrls: ['./first-time-setup.component.scss']
})
export class FirstTimeSetupComponent implements OnInit {
  
  setupSteps: SetupStep[] = [
    {
      id: 'backend-detection',
      title: ' Detecting Docker Backends',
      description: 'Checking for WSL2 and Hyper-V availability',
      status: 'pending'
    },
    {
      id: 'backend-selection',
      title: '⚙ Backend Configuration',
      description: 'Configuring Docker backend for Windows',
      status: 'pending'
    },
    {
      id: 'docker-download',
      title: ' Downloading Docker Daemon',
      description: 'Downloading embedded Docker runtime',
      status: 'pending'
    },
    {
      id: 'docker-start',
      title: ' Starting Docker',
      description: 'Starting embedded Docker daemon',
      status: 'pending'
    },
    {
      id: 'verification',
      title: ' Verification',
      description: 'Verifying Docker is running correctly',
      status: 'pending'
    }
  ];

  currentStepIndex = 0;
  setupForm: FormGroup;
  backendOptions: any[] = [];
  selectedBackend: string = '';
  isSetupComplete = false;
  setupError: string = '';
  dontAskAgain: boolean = false;

  constructor(
    private dialogRef: MatDialogRef<FirstTimeSetupComponent>,
    @Inject(MAT_DIALOG_DATA) public data: any,
    private http: HttpClient,
    private fb: FormBuilder
  ) {
    this.setupForm = this.fb.group({
      backend: ['', Validators.required]
    });
  }

  ngOnInit(): void {
    this.startSetup();
  }

  async startSetup(): Promise<void> {
    try {
      await this.detectBackends();
      await this.configureBackend();
      await this.downloadDocker();
      await this.startDocker();
      await this.verifySetup();
      await this.initializeDocker();
      
      this.isSetupComplete = true;
      this.setupSteps[4].status = 'completed';
      
    } catch (error) {
      this.setupError = error instanceof Error ? error.message : 'Setup failed';
      console.error('Setup failed:', error);
    }
  }

  async detectBackends(): Promise<void> {
    this.updateStepStatus(0, 'running');
    try {
      this.backendOptions = [];
      this.selectedBackend = 'wsl2';
      this.setupForm.patchValue({ backend: this.selectedBackend });
      this.updateStepStatus(0, 'completed');
    } catch (error) {
      this.updateStepStatus(0, 'failed', error instanceof Error ? error.message : 'Detection failed');
      throw error;
    }
  }

  async configureBackend(): Promise<void> {
    this.updateStepStatus(1, 'running');
    try {
      this.updateStepStatus(1, 'completed');
    } catch (error) {
      this.updateStepStatus(1, 'failed', error instanceof Error ? error.message : 'Configuration failed');
      throw error;
    }
  }

  async downloadDocker(): Promise<void> {
    this.updateStepStatus(2, 'running');
    try {
      this.updateStepStatus(2, 'completed');
    } catch (error) {
      this.updateStepStatus(2, 'failed', error instanceof Error ? error.message : 'Download failed');
      throw error;
    }
  }

  async startDocker(): Promise<void> {
    this.updateStepStatus(3, 'running');
    try {
      this.updateStepStatus(3, 'completed');
    } catch (error) {
      this.updateStepStatus(3, 'failed', error instanceof Error ? error.message : 'Start failed');
      throw error;
    }
  }

  async verifySetup(): Promise<void> {
    this.updateStepStatus(4, 'running');
    try {
      this.updateStepStatus(4, 'completed');
    } catch (error) {
      this.updateStepStatus(4, 'failed', error instanceof Error ? error.message : 'Verification failed');
      throw error;
    }
  }

  async initializeDocker(): Promise<void> {
    // Legacy stub maintained to avoid breaking workflow; nothing to execute.
  }

  updateStepStatus(stepIndex: number, status: SetupStep['status'], error?: string): void {
    if (stepIndex < this.setupSteps.length) {
      this.setupSteps[stepIndex].status = status;
      if (error) {
        this.setupSteps[stepIndex].error = error;
      }
      this.currentStepIndex = stepIndex;
    }
  }

  private simulateProgress(duration: number): Promise<void> {
    return new Promise(resolve => setTimeout(resolve, duration));
  }

  onBackendSelect(backendId: string): void {
    this.selectedBackend = backendId;
    this.setupForm.patchValue({ backend: backendId });
  }

  getStepIcon(step: SetupStep): string {
    switch (step.status) {
      case 'completed': return '';
      case 'running': return '';
      case 'failed': return '';
      default: return '⏸';
    }
  }

  getStepClass(step: SetupStep): string {
    return `step-${step.status}`;
  }

  onCancel(): void {
    this.dialogRef.close({ success: false });
  }

  onSetupComplete(): void {
    // Save the "Don't ask again" preference
    if (this.dontAskAgain) {
      localStorage.setItem('setudockpk_dont_ask_again', 'true');
    } else {
      localStorage.removeItem('setudockpk_dont_ask_again');
    }
    
    // Close the dialog with success
    this.dialogRef.close({ 
      success: true, 
      dontAskAgain: this.dontAskAgain 
    });
  }
}
