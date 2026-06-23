import { Component, OnInit } from '@angular/core';
import { DockerService } from '../../services/docker.service';
import { ChartData } from 'chart.js';

@Component({
  selector: 'app-cpu-usage',
  templateUrl: './cpu-usage.component.html'
})
export class CpuUsageComponent implements OnInit {
  host = 0;
  chartData: ChartData<'doughnut'> = { datasets: [], labels: ['CPU'] };

  constructor(private dockerService: DockerService) {}

  ngOnInit(): void {
    this.refresh();
    setInterval(() => this.refresh(), 5000);
  }

  refresh() {
    this.dockerService.getHostCpuUsage().subscribe((d: any) => {
      this.host = d?.totalUsage || 0;
      this.chartData = {
        labels: ['Used', 'Free'],
        datasets: [{ data: [this.host * 100, 100 - (this.host * 100)], backgroundColor: ['#36A2EB', '#E0E0E0'] }]
      };
    });
  }
}


