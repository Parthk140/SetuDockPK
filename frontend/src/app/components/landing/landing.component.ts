import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { AIConfigDialogComponent } from '../ai-config-dialog/ai-config-dialog.component';
import { DockerSetupComponent } from '../docker-setup/docker-setup.component';
import { ConfigurationService } from '../../services/configuration.service';
import { SetupService } from '../../services/setup.service';

@Component({
  selector: 'app-landing',
  templateUrl: './landing.component.html'
})
export class LandingComponent implements OnInit {
  constructor(
    private router: Router,
    private dialog: MatDialog,
    private configService: ConfigurationService,
    private setupService: SetupService
  ) {}

  ngOnInit(): void {
    console.log(' Landing component initialized');
    // Don't auto-run setup checks - redirect to setup page instead
    // Users can access setup manually if needed
  }

  // Navigation methods
  navigateToDashboard(): void {
    this.router.navigate(['/dashboard']);
  }

  navigateToContainers(): void {
    this.router.navigate(['/containers']);
  }

  navigateToImages(): void {
    this.router.navigate(['/images']);
  }

  navigateToSettings(): void {
    this.router.navigate(['/settings']);
  }

  launch(): void {
    // Check if AI configuration dialog should be shown
    const aiConfig = this.configService.aiConfig;
    
    if (aiConfig.showConfigurationDialog) {
      this.showAIConfigDialog();
    } else {
      // Navigate directly to dashboard
      this.router.navigate(['/dashboard']);
    }
  }

  private checkDockerSetup(): void {
    console.log('🔍 Landing: Checking Docker setup status...');
    
    // Always check the actual system status first (ignore localStorage for now)
    console.log('🔍 Landing: Checking actual system status...');
    this.setupService.checkSystemSetupRequired().then(setupRequired => {
      if (setupRequired) {
        console.log('⚠️ Landing: Setup required by system, showing modal...');
        setTimeout(() => {
          this.showDockerSetupModal();
        }, 1500);
      } else {
        console.log('✅ Landing: Setup not needed');
      }       
    }).catch(error => {
      console.error('❌ Landing: Error checking system status:', error);
      // If backend check fails, show setup UI anyway
      console.log('⚠️ Landing: Backend check failed, showing setup UI as fallback');
      setTimeout(() => {
        this.showDockerSetupModal();
      }, 1500);
    });
  }

  private checkAIConfiguration(): void {
    const aiConfig = this.configService.aiConfig;
    
    // Only show dialog if this is the first time and dialog is enabled
    if (aiConfig.showConfigurationDialog) {
      // Wait a bit for the landing page to be visible, then show dialog
      setTimeout(() => {
        this.showAIConfigDialog();
      }, 1000);
    }
  }



  private showAIConfigDialog(): void {
    const dialogRef = this.dialog.open(AIConfigDialogComponent, {
      width: '600px',
      maxWidth: '90vw',
      disableClose: false, // Allow closing by clicking outside
      data: { isFirstTime: true }
    });

    dialogRef.afterClosed().subscribe((result) => {
      if (result) {
        // Configuration was saved or skipped, navigate to dashboard
        this.router.navigate(['/dashboard']);
      } else {
        // User cancelled, still navigate to dashboard
        this.router.navigate(['/dashboard']);
      }
    });
  }

  private showDockerSetupModal(): void {
    console.log('🚀 Landing: Opening Docker setup modal with progress bars...');
    const dialogRef = this.dialog.open(DockerSetupComponent, {
      width: '100vw',
      height: '100vh',
      maxWidth: '100vw',
      maxHeight: '100vh',
      panelClass: 'fullscreen-dialog',
      disableClose: true, // Prevent closing during setup
      data: { isFirstTime: true }
    });

    dialogRef.afterClosed().subscribe((result) => {
      console.log('🔚 Landing: Docker setup modal closed with result:', result);
      if (result && result.setupComplete) {
        console.log('✅ Landing: Setup completed successfully!');
        // Refresh the page to update connection status
        window.location.reload();
      } else {
        console.log('⚠️ Landing: Setup not completed, staying on landing page');
      }
    });
  }
  openDockerSetup(): void {
    this.showDockerSetupModal();
  }
  
  forceSetup(): void {
    console.log('🔧 Landing: Force setup triggered');
    this.showDockerSetupModal();
  }
}


