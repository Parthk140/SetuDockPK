import { Component, OnInit, Inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { ConfigurationService, UserConfiguration } from '../../services/configuration.service';

@Component({
  selector: 'app-ai-config-dialog',
  templateUrl: './ai-config-dialog.component.html',
  styleUrls: ['./ai-config-dialog.component.scss']
})
export class AIConfigDialogComponent implements OnInit {
  configForm: FormGroup;
  isLoading = false;
  showAdvanced = false;

  providers = [
    { value: 'mock', label: 'Mock AI (Demo)', description: 'For testing and demonstration purposes' },
    { value: 'openai', label: 'OpenAI GPT', description: 'Use OpenAI\'s GPT models' },
    { value: 'custom', label: 'Custom Provider', description: 'Connect to your own AI service' }
  ];

  models = [
    { value: 'gpt-3.5-turbo', label: 'GPT-3.5 Turbo', provider: 'openai' },
    { value: 'gpt-4', label: 'GPT-4', provider: 'openai' },
    { value: 'gpt-4-turbo', label: 'GPT-4 Turbo', provider: 'openai' }
  ];

  constructor(
    private fb: FormBuilder,
    private configService: ConfigurationService,
    private dialogRef: MatDialogRef<AIConfigDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: { isFirstTime: boolean }
  ) {
    this.configForm = this.fb.group({
      enabled: [true],
      provider: ['mock'],
      apiKey: [''],
      model: ['gpt-3.5-turbo'],
      showConfigurationDialog: [true]
    });
  }

  ngOnInit(): void {
    const currentConfig = this.configService.aiConfig;
    this.configForm.patchValue(currentConfig);
    
    // Set up provider change listener
    this.configForm.get('provider')?.valueChanges.subscribe(provider => {
      this.onProviderChange(provider);
    });
    
    this.onProviderChange(currentConfig.provider);
  }

  onProviderChange(provider: string): void {
    const apiKeyControl = this.configForm.get('apiKey');
    const modelControl = this.configForm.get('model');
    
    if (provider === 'mock') {
      apiKeyControl?.clearValidators();
      modelControl?.clearValidators();
    } else if (provider === 'openai') {
      apiKeyControl?.setValidators([Validators.required]);
      modelControl?.setValidators([Validators.required]);
    } else if (provider === 'custom') {
      apiKeyControl?.setValidators([Validators.required]);
      modelControl?.clearValidators();
    }
    
    apiKeyControl?.updateValueAndValidity();
    modelControl?.updateValueAndValidity();
  }

  getFilteredModels(): any[] {
    const provider = this.configForm.get('provider')?.value;
    return this.models.filter(model => model.provider === provider);
  }

  onSubmit(): void {
    if (this.configForm.valid) {
      this.isLoading = true;
      
      const formValue = this.configForm.value;
      const aiConfig = {
        enabled: formValue.enabled,
        provider: formValue.provider,
        apiKey: formValue.apiKey,
        model: formValue.model,
        showConfigurationDialog: formValue.showConfigurationDialog
      };

      this.configService.updateAIConfig(aiConfig);
      
      // Close dialog after a short delay to show loading state
      setTimeout(() => {
        this.dialogRef.close(aiConfig);
      }, 500);
    }
  }

  onCancel(): void {
    this.dialogRef.close();
  }

  onSkip(): void {
    // Use default configuration but disable the startup dialog
    const defaultConfig = {
      enabled: true,
      provider: 'mock' as const,
      apiKey: '',
      model: 'gpt-3.5-turbo',
      showConfigurationDialog: false
    };

    this.configService.updateAIConfig(defaultConfig);
    this.configService.markConfigurationSeen();
    this.dialogRef.close(defaultConfig);
  }

  onDisableAI(): void {
    this.configForm.patchValue({
      enabled: false,
      showConfigurationDialog: false
    });
    this.onSubmit();
  }

  get apiKeyRequired(): boolean {
    const provider = this.configForm.get('provider')?.value;
    return provider !== 'mock';
  }

  get isFirstTime(): boolean {
    return this.data?.isFirstTime || false;
  }
}
