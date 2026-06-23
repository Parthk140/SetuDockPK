import { Component, OnInit, Output, EventEmitter } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ConfigurationService } from '../../services/configuration.service';

@Component({
  selector: 'app-ai-config-content',
  templateUrl: './ai-config-content.component.html',
  styleUrls: ['./ai-config-content.component.scss']
})
export class AIConfigContentComponent implements OnInit {
  @Output() configComplete = new EventEmitter<boolean>();
  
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
    private configService: ConfigurationService
  ) {
    this.configForm = this.fb.group({
      enabled: [true],
      provider: ['mock'],
      apiKey: [''],
      model: ['gpt-3.5-turbo'],
      showConfigurationDialog: [false] // Don't show dialog on startup by default
    });
  }

  ngOnInit(): void {
    const currentConfig = this.configService.aiConfig;
    if (currentConfig) {
      this.configForm.patchValue({
        enabled: currentConfig.enabled !== false,
        provider: currentConfig.provider || 'mock',
        apiKey: currentConfig.apiKey || '',
        model: currentConfig.model || 'gpt-3.5-turbo',
        showConfigurationDialog: currentConfig.showConfigurationDialog || false
      });
    }
  }

  get apiKeyRequired(): boolean {
    const provider = this.configForm.get('provider')?.value;
    return provider === 'openai' || provider === 'custom';
  }

  getFilteredModels() {
    const provider = this.configForm.get('provider')?.value;
    return this.models.filter(m => m.provider === provider);
  }

  onSubmit(): void {
    if (this.configForm.valid) {
      this.isLoading = true;
      
      const formValue = this.configForm.value;
      const config: any = {
        enabled: formValue.enabled,
        provider: formValue.provider,
        apiKey: formValue.apiKey || '',
        model: formValue.model || 'gpt-3.5-turbo',
        showConfigurationDialog: formValue.showConfigurationDialog
      };

      try {
        this.configService.updateAIConfig(config);
        this.isLoading = false;
        this.configComplete.emit(true);
      } catch (error) {
        console.error('Failed to save AI configuration:', error);
        this.isLoading = false;
        this.configComplete.emit(false);
      }
    }
  }

  onSkip(): void {
    // Mark as skipped - don't show dialog on startup
    this.configService.updateAIConfig({ showConfigurationDialog: false });
    this.configComplete.emit(true);
  }
}
