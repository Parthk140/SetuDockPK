import { Component, OnInit, Inject } from '@angular/core';
import { MatDialog, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DockerService } from '../../services/docker.service';
import { Container } from '../../models/container.model';

@Component({
  selector: 'app-container-list',
  templateUrl: './container-list.component.html',
  styleUrls: ['./container-list.component.css']
})
export class ContainerListComponent implements OnInit {
  containers: Container[] = [];

  constructor(public dockerService: DockerService, private dialog: MatDialog, private snackBar: MatSnackBar) {}

  ngOnInit(): void {
    this.dockerService.containers$.subscribe(cs => {
      this.containers = cs;
      // Debug: Log container details
      cs?.forEach(c => {
        console.log(`Container ${c.name}:`, {
          image: c.image,
          status: c.status,
          ports: c.ports,
          created: c.created,
          size: c.size,
          command: c.command
        });
      });
    });
  }

  getStatusClass(status: string): string {
    switch (status?.toLowerCase()) {
      case 'running':
        return 'status-running';
      case 'exited':
      case 'stopped':
        return 'status-stopped';
      case 'created':
        return 'status-created';
      case 'paused':
        return 'status-paused';
      default:
        return 'status-unknown';
    }
  }

  isRunning(status: string): boolean {
    return status?.toLowerCase() === 'running';
  }

  isStartable(status: string): boolean {
    const lowerStatus = status?.toLowerCase();
    return lowerStatus === 'exited' || lowerStatus === 'stopped' || lowerStatus === 'created';
  }

  startContainer(containerId: string): void {
    this.dockerService.startContainer(containerId).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.snackBar.open('Container started successfully', 'Close', { duration: 3000 });
        } else {
          this.snackBar.open(response.message || 'Failed to start container', 'Close', { duration: 5000 });
        }
      },
      error: (error) => {
        console.error('Error starting container:', error);
        this.snackBar.open('Error starting container: ' + error.message, 'Close', { duration: 5000 });
      }
    });
  }

  stopContainer(containerId: string): void {
    this.dockerService.stopContainer(containerId).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.snackBar.open('Container stopped successfully', 'Close', { duration: 3000 });
        } else {
          this.snackBar.open(response.message || 'Failed to stop container', 'Close', { duration: 5000 });
        }
      },
      error: (error) => {
        console.error('Error stopping container:', error);
        this.snackBar.open('Error stopping container: ' + error.message, 'Close', { duration: 5000 });
      }
    });
  }

  restartContainer(containerId: string): void {
    this.dockerService.restartContainer(containerId).subscribe({
      next: (response: any) => {
        if (response.success) {
          this.snackBar.open('Container restarted successfully', 'Close', { duration: 3000 });
        } else {
          this.snackBar.open(response.message || 'Failed to restart container', 'Close', { duration: 5000 });
        }
      },
      error: (error) => {
        console.error('Error restarting container:', error);
        this.snackBar.open('Error restarting container: ' + error.message, 'Close', { duration: 5000 });
      }
    });
  }

  confirmDelete(container: Container): void {
    const dialogRef = this.dialog.open(DeleteConfirmDialogComponent, {
      width: '400px',
      data: { name: container.name, id: container.id }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.dockerService.removeContainer(container.id).subscribe({
          next: (response: any) => {
            if (response.success) {
              this.snackBar.open('Container deleted successfully', 'Close', { duration: 3000 });
            } else {
              this.snackBar.open(response.message || 'Failed to delete container', 'Close', { duration: 5000 });
            }
          },
          error: (error) => {
            console.error('Error deleting container:', error);
            this.snackBar.open('Error deleting container: ' + error.message, 'Close', { duration: 5000 });
          }
        });
      }
    });
  }
}

// Simple confirmation dialog component
@Component({
  selector: 'app-delete-confirm-dialog',
  template: `
    <h2 mat-dialog-title>Delete Container</h2>
    <mat-dialog-content>
      <p>Are you sure you want to delete container <strong>{{ data.name }}</strong>?</p>
      <p class="text-warn">This action cannot be undone.</p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancel</button>
      <button mat-button color="warn" [mat-dialog-close]="true">Delete</button>
    </mat-dialog-actions>
  `
})
export class DeleteConfirmDialogComponent {
  constructor(@Inject(MAT_DIALOG_DATA) public data: { name: string; id: string }) {}
}


