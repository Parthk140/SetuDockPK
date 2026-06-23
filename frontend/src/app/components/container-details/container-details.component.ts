import { Component } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { DockerService } from '../../services/docker.service';
import { Container } from '../../models/container.model';

@Component({
  selector: 'app-container-details',
  templateUrl: './container-details.component.html',
  styleUrls: ['./container-details.component.css']
})
export class ContainerDetailsComponent {
  containerId = '';
  container: Container | null = null;

  constructor(private route: ActivatedRoute, private dockerService: DockerService) {
    this.route.params.subscribe(p => {
      this.containerId = p['id'];
      this.dockerService.containers$.subscribe(cs => {
        this.container = cs?.find(x => x.id === this.containerId) || null;
      });
    });
  }
}


