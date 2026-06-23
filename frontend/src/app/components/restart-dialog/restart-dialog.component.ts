import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { RestartDialogData } from '../../services/restart.service';

@Component({
  selector: 'app-restart-dialog',
  templateUrl: './restart-dialog.component.html',
  styleUrls: ['./restart-dialog.component.scss']
})
export class RestartDialogComponent {
  
  constructor(
    public dialogRef: MatDialogRef<RestartDialogComponent>,
    @Inject(MAT_DIALOG_DATA) public data: RestartDialogData
  ) {}

  onRestart(): void {
    this.dialogRef.close({ restart: true });
  }

  onCancel(): void {
    this.dialogRef.close({ restart: false });
  }

  getRestartIcon(): string {
    switch (this.data.restartType) {
      case 'ai':
        return 'smart_toy';
      case 'docker':
        return 'docker';
      case 'both':
        return 'refresh';
      default:
        return 'refresh';
    }
  }

  getRestartTypeText(): string {
    switch (this.data.restartType) {
      case 'ai':
        return 'AI Configuration';
      case 'docker':
        return 'Docker Configuration';
      case 'both':
        return 'Application';
      default:
        return 'Application';
    }
  }
}
