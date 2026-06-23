import { Injectable } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';

export interface RestartDialogData {
  title: string;
  message: string;
  restartType: 'ai' | 'docker' | 'both';
}

@Injectable({
  providedIn: 'root'
})
export class RestartService {
  
  constructor(
    private dialog: MatDialog,
    private snackBar: MatSnackBar,
    private router: Router
  ) {}

  /**
   * Show restart dialog and handle restart process
   */
  showRestartDialog(data: RestartDialogData): Promise<boolean> {
    return new Promise((resolve) => {
      // For now, just show a simple confirmation and restart
      const confirmed = confirm(`${data.title}\n\n${data.message}\n\nDo you want to restart now?`);
      if (confirmed) {
        this.performRestart(data.restartType);
        resolve(true);
      } else {
        resolve(false);
      }
    });
  }

  /**
   * Perform the actual restart based on type
   */
  private performRestart(restartType: 'ai' | 'docker' | 'both'): void {
    console.log(` Performing ${restartType} restart...`);
    
    // Show restart notification
    this.snackBar.open(' Restarting application...', 'OK', {
      duration: 3000,
      horizontalPosition: 'center',
      verticalPosition: 'top'
    });

    // Set restart flag in localStorage
    localStorage.setItem('setudockpk_restart_required', restartType);
    localStorage.setItem('setudockpk_restart_timestamp', Date.now().toString());

    // Wait a moment for the notification to show, then restart
    setTimeout(() => {
      this.triggerRestart();
    }, 1000);
  }

  /**
   * Trigger application restart
   */
  private triggerRestart(): void {
    // Method 1: Try to reload the page
    try {
      window.location.reload();
    } catch (error) {
      console.error('Failed to reload page:', error);
      
      // Method 2: Navigate to landing page and reload
      this.router.navigate(['/']).then(() => {
        setTimeout(() => {
          window.location.reload();
        }, 100);
      });
    }
  }

  /**
   * Check if restart is required on app startup
   */
  checkRestartRequired(): boolean {
    const restartRequired = localStorage.getItem('setudockpk_restart_required');
    const restartTimestamp = localStorage.getItem('setudockpk_restart_timestamp');
    
    if (restartRequired && restartTimestamp) {
      const timestamp = parseInt(restartTimestamp);
      const now = Date.now();
      
      // Only consider restart if it was requested within the last 30 seconds
      if (now - timestamp < 30000) {
        localStorage.removeItem('setudockpk_restart_required');
        localStorage.removeItem('setudockpk_restart_timestamp');
        
        // Show restart completion notification
        this.snackBar.open(' Application restarted successfully!', 'OK', {
          duration: 5000,
          horizontalPosition: 'center',
          verticalPosition: 'top'
        });
        
        return true;
      } else {
        // Clear old restart flags
        localStorage.removeItem('setudockpk_restart_required');
        localStorage.removeItem('setudockpk_restart_timestamp');
      }
    }
    
    return false;
  }

  /**
   * Force restart without dialog (for critical changes)
   */
  forceRestart(restartType: 'ai' | 'docker' | 'both'): void {
    console.log(` Force restarting for ${restartType}...`);
    this.performRestart(restartType);
  }
}
