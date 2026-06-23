import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { ConfigurationService } from '../../services/configuration.service';
import { SetupService } from '../../services/setup.service';

@Component({
  selector: 'app-setup',
  templateUrl: './setup.component.html',
  styleUrls: ['./setup.component.scss']
})
export class SetupComponent implements OnInit {
  selectedTab = 0;
  dockerSetupRequired = false;
  aiConfigRequired = false;

  constructor(
    private router: Router,
    private configService: ConfigurationService,
    private setupService: SetupService
  ) {}

  ngOnInit(): void {
    console.log('🔧 Setup component initialized');
    
    // Check what setup is needed (but don't auto-run)
    this.checkSetupRequirements();
  }

  private async checkSetupRequirements(): Promise<void> {
    // Check Docker setup requirement
    try {
      const dockerRequired = await this.setupService.checkSystemSetupRequired();
      this.dockerSetupRequired = dockerRequired;
      console.log('🔍 Docker setup required:', dockerRequired);
      
      // If Docker setup is required, show that tab first
      if (dockerRequired) {
        this.selectedTab = 0;
      }
    } catch (error) {
      console.error('❌ Error checking Docker setup:', error);
      // Don't assume setup is required on error
      this.dockerSetupRequired = false;
    }

    // Check AI configuration requirement
    const aiConfig = this.configService.aiConfig;
    this.aiConfigRequired = aiConfig.showConfigurationDialog;
    console.log('🔍 AI config required:', this.aiConfigRequired);
    
    // If only AI config is needed, show that tab
    if (!this.dockerSetupRequired && this.aiConfigRequired) {
      this.selectedTab = 1;
    }
    
    // If nothing is required, go to dashboard
    if (!this.dockerSetupRequired && !this.aiConfigRequired) {
      console.log('✅ No setup required, redirecting to dashboard');
      setTimeout(() => {
        this.router.navigate(['/dashboard']);
      }, 1000);
    }
  }

  onDockerSetupComplete(success: boolean): void {
    // Re-check setup requirements after Docker setup
    this.checkSetupRequirements().then(() => {
      if (success && !this.dockerSetupRequired) {
        console.log('✅ Docker setup completed');
        
        // If AI config is also needed, switch to that tab
        if (this.aiConfigRequired) {
          this.selectedTab = 1;
        } else {
          // Otherwise go to dashboard
          setTimeout(() => {
            this.router.navigate(['/dashboard']);
          }, 2000);
        }
      }
    });
  }

  onAIConfigComplete(success: boolean): void {
    if (success) {
      console.log('✅ AI config completed');
      this.aiConfigRequired = false;
      this.configService.aiConfig.showConfigurationDialog = false;
      
      // Go to dashboard
      setTimeout(() => {
        this.router.navigate(['/dashboard']);
      }, 1000);
    }
  }

  skipToDashboard(): void {
    // Mark AI config as skipped
    this.configService.aiConfig.showConfigurationDialog = false;
    this.router.navigate(['/dashboard']);
  }
}
