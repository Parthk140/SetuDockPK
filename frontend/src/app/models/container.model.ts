export interface Container {
  id: string;
  name: string;
  image: string;
  status: string;
  ports: string[];
  created: string;
  size: string;
  command: string;
  cpuUsage?: number;
  memoryUsage?: number;
  networkUsage?: number;
}

export interface ContainerStats {
  containerId: string;
  cpuUsage: number;
  memoryUsage: number;
  networkRx: number;
  networkTx: number;
  timestamp: number;
}

export interface ContainerAction {
  containerId: string;
  action: 'start' | 'stop' | 'restart' | 'remove';
  success: boolean;
  message?: string;
}
