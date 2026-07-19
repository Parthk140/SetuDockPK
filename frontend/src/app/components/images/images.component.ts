import { Component, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatDialog } from '@angular/material/dialog';

interface Image {
  id: string;
  tags: string[];
  size: string;
  created: string;
  parentId: string;
  repoDigests: string[];
}

interface SystemInfo {
  images: number;
  containers: number;
  volumes: number;
  networks: number;
  imagesSize: string;
  containersSize: string;
  volumesSize: string;
  buildCacheSize: string;
  totalSize: string;
}

@Component({
  selector: 'app-images',
  templateUrl: './images.component.html',
  styleUrls: ['./images.component.css']
})
export class ImagesComponent implements OnInit {
  images: Image[] = [];
  loading = false;
  isCompacting=false;
  systemInfo: SystemInfo = {
    images: 0,
    containers: 0,
    volumes: 0,
    networks: 0,
    imagesSize: '0 B',
    containersSize: '0 B',
    volumesSize: '0 B',
    buildCacheSize: '0 B',
    totalSize: '0 B'
  };

  constructor(
    private http: HttpClient,
    private snackBar: MatSnackBar,
    private dialog: MatDialog
  ) {}

  ngOnInit(): void {
    this.loadImages();
    this.loadSystemInfo();
  }

  loadImages(): void {
    this.loading = true;
    this.http.get<Image[]>('/api/images')
      .subscribe({
        next: (images) => {
          this.images = images;
          this.loading = false;
        },
        error: (error) => {
          console.error('Failed to load images:', error);
          this.snackBar.open('Failed to load images: ' + error.message, 'Close', { duration: 5000 });
          this.loading = false;
        }
      });
  }

  pullImage(): void {
    const imageName = prompt('Enter image name to pull (e.g., nginx:latest):');
    if (!imageName) return;

    this.http.post(`/api/images/${imageName}/pull`, {})
      .subscribe({
        next: (response: any) => {
          if (response.success) {
            this.snackBar.open('Image pulled successfully', 'Close', { duration: 3000 });
            this.loadImages(); // Refresh the list
          } else {
            this.snackBar.open(response.message || 'Failed to pull image', 'Close', { duration: 5000 });
          }
        },
        error: (error) => {
          console.error('Error pulling image:', error);
          this.snackBar.open('Error pulling image: ' + error.message, 'Close', { duration: 5000 });
        }
      });
  }

  removeImage(imageId: string): void {
    if (confirm('Are you sure you want to remove this image?')) {
      this.http.delete(`/api/images/${imageId}`)
        .subscribe({
          next: (response: any) => {
            if (response.success) {
              this.snackBar.open('Image removed successfully', 'Close', { duration: 3000 });
              this.loadImages(); // Refresh the list
            } else {
              this.snackBar.open(response.message || 'Failed to remove image', 'Close', { duration: 5000 });
            }
          },
          error: (error) => {
            console.error('Error removing image:', error);
            this.snackBar.open('Error removing image: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  cleanupUnusedImages(): void {
    if (confirm('Remove all unused images? This will free up disk space.')) {
      this.http.delete('/api/images/unused')
        .subscribe({
          next: (response: any) => {
            if (response.success) {
              this.snackBar.open('Cleanup completed', 'Close', { duration: 3000 });
              this.loadImages(); // Refresh the list
            } else {
              this.snackBar.open(response.message || 'Failed to cleanup images', 'Close', { duration: 5000 });
            }
          },
          error: (error) => {
            console.error('Error cleaning up images:', error);
            this.snackBar.open('Error cleaning up images: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  getImageName(image: Image): string {
    if (image.tags && image.tags.length > 0 && image.tags[0] !== '<none>:<none>') {
      return image.tags[0];
    }
    return image.id.substring(0, 12);
  }

  getImageTag(image: Image): string {
    if (image.tags && image.tags.length > 0 && image.tags[0] !== '<none>:<none>') {
      const tag = image.tags[0];
      const parts = tag.split(':');
      return parts.length > 1 ? parts[1] : 'latest';
    }
    return 'none';
  }

  getImageRepo(image: Image): string {
    if (image.tags && image.tags.length > 0 && image.tags[0] !== '<none>:<none>') {
      const tag = image.tags[0];
      const parts = tag.split(':');
      return parts[0];
    }
    return 'none';
  }

  loadSystemInfo(): void {
    this.http.get<any>('/api/system/df')
      .subscribe({
        next: (response) => {
          this.systemInfo = {
            images: response.images || 0,
            containers: response.containers || 0,
            volumes: response.volumes || 0,
            networks: response.networks || 0,
            imagesSize: response.imagesSize || '0 B',
            containersSize: response.containersSize || '0 B',
            volumesSize: response.volumesSize || '0 B',
            buildCacheSize: response.buildCacheSize || '0 B',
            totalSize: response.totalSize || '0 B'
          };
        },
        error: (error) => {
          console.error('Failed to load system info:', error);
        }
      });
  }

  // Prune Methods
  pruneUnusedImages(): void {
    if (confirm('Remove unused images? This will remove dangling images that are not referenced by any container.')) {
      this.http.post('/api/system/prune', { imagesAll: true })
        .subscribe({
          next: (response: any) => {
            this.showPruneResult('Images', response);
            this.loadImages();
            this.loadSystemInfo();
          },
          error: (error) => {
            this.snackBar.open('Failed to prune images: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  pruneAllImages(): void {
    if (confirm(' WARNING: This will remove ALL unused images, not just dangling ones. This action cannot be undone. Continue?')) {
      this.http.post('/api/system/prune', { images: true, force: true })
        .subscribe({
          next: (response: any) => {
            this.showPruneResult('All Images', response);
            this.loadImages();
            this.loadSystemInfo();
          },
          error: (error) => {
            this.snackBar.open('Failed to prune all images: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  pruneContainers(): void {
    if (confirm('Remove all stopped containers? This will free up disk space.')) {
      this.http.post('/api/system/prune', { containers: true })
        .subscribe({
          next: (response: any) => {
            this.showPruneResult('Containers', response);
            this.loadSystemInfo();
          },
          error: (error) => {
            this.snackBar.open('Failed to prune containers: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  pruneVolumes(): void {
    if (confirm('Remove all unused volumes?  This will delete volume data that is not used by any container.')) {
      this.http.post('/api/system/prune', { volumes: true })
        .subscribe({
          next: (response: any) => {
            this.showPruneResult('Volumes', response);
            this.loadSystemInfo();
          },
          error: (error) => {
            this.snackBar.open('Failed to prune volumes: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  pruneNetworks(): void {
    if (confirm('Remove all unused networks? This will remove custom networks not used by any container.')) {
      this.http.post('/api/system/prune', { networks: true })
        .subscribe({
          next: (response: any) => {
            this.showPruneResult('Networks', response);
            this.loadSystemInfo();
          },
          error: (error) => {
            this.snackBar.open('Failed to prune networks: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  pruneSystem(): void {
    if (confirm(' Complete system cleanup? This will remove ALL unused containers, networks, images (dangling), and build cache. Continue?')) {
      this.http.post('/api/system/prune', { 
        images: true, 
        containers: true, 
        volumes: true, 
        networks: true 
      })
        .subscribe({
          next: (response: any) => {
            this.showPruneResult('System', response);
            this.loadImages();
            this.loadSystemInfo();
          },
          error: (error) => {
            this.snackBar.open('Failed to prune system: ' + error.message, 'Close', { duration: 5000 });
          }
        });
    }
  }

  private showPruneResult(type: string, response: any): void {
    const results = response.results || {};
    let totalItems = 0;
    let totalSpace = '';

    // Sum up results across all prune types
    Object.values(results).forEach((r: any) => {
        totalItems += (r.imagesDeleted || r.containersDeleted || r.volumesDeleted || 0);
    });

    this.snackBar.open(
        `✅ ${type} cleanup completed! Removed ${totalItems} items.`,
        'Close',
        { duration: 3000 }
    );

    // Ask about disk compaction if pending
    if (response.diskCompactionPending) {
        setTimeout(() => {
            const reclaim = confirm(
                'Windows disk space can be reclaimed now.\n\n' +
                'This will briefly restart Docker (running containers will stop).\n\n' +
                'Reclaim disk space now?'
            );
            if (reclaim) {
                this.isCompacting=true;
                this.http.post('/api/system/compact-now', {}).subscribe({
                    next: () => {
                        this.isCompacting=false;
                        this.snackBar.open(
                            '✅ Disk compacted and Docker restarted successfully',
                            'Close',
                            { duration: 5000 }
                        );
                    },
                    error: (error) => {
                        this.snackBar.open(
                            '❌ Compaction failed: ' + error.message,
                            'Close',
                            { duration: 5000 }
                        );
                    }
                });
            } else {
                this.snackBar.open(
                    'ℹ️ Space will be reclaimed automatically when SetuDockPK restarts',
                    'Close',
                    { duration: 5000 }
                );
            }
        }, 500); // small delay so prune snackbar shows first
    }
}
}
