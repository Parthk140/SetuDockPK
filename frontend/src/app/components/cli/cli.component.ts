import { Component, OnInit, OnChanges, ViewChild, ElementRef, Input, SimpleChanges } from '@angular/core';
import { DockerService } from '../../services/docker.service';

interface CommandEntry {
  command: string;
  output: string[];
  success: boolean;
  timestamp: Date;
}

@Component({
  selector: 'app-cli',
  templateUrl: './cli.component.html',
  styleUrls: ['./cli.component.css']
})
export class CliComponent implements OnInit, OnChanges {
  @Input() containerId: string = '';
  @ViewChild('terminal') terminal!: ElementRef;
  @ViewChild('commandInput') commandInput!: ElementRef;

  currentCommand = '';
  commandHistory: CommandEntry[] = [];
  historyIndex = -1;
  commandBuffer: string[] = [];

  constructor(private dockerService: DockerService) {}

  ngOnInit(): void {
    // Add welcome message
    this.addWelcomeMessage();
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['containerId'] && changes['containerId'].currentValue) {
      // Container changed, clear history and show new welcome
      this.clearHistory();
    }
  }

  addWelcomeMessage(): void {
    const welcome: CommandEntry = {
      command: 'welcome',
      output: [
        'SetuDockPK Linux Container Shell',
        'Welcome to the Linux shell environment.',
        'Local commands (instant): ls, pwd, whoami, date, env, uname, ps',
        'Container commands: ls -la, cd, cat, mkdir, rm, grep, find',
        '',
        'Examples:',
        '  ls                         - List directory (local)',
        '  ls -la                     - List files in container',
        '  pwd                        - Show current directory',
        '  whoami                     - Show current user',
        '  date                       - Show current date/time',
        '',
        'Use ↑/↓ arrows to navigate command history.',
        'Type \'help\' for complete command list.'
      ],
      success: true,
      timestamp: new Date()
    };
    this.commandHistory.push(welcome);
  }

  executeCommand(): void {
    if (!this.currentCommand.trim()) return;

    // Add command to buffer for history
    this.commandBuffer.unshift(this.currentCommand.trim());
    if (this.commandBuffer.length > 50) {
      this.commandBuffer.pop();
    }

    const command = this.currentCommand.trim();
    this.currentCommand = '';

    // Handle local CLI commands (no container needed)
    if (this.handleLocalCommand(command)) {
      return;
    }

    if (!this.containerId) {
      this.showError('No container selected. Please select a container first.');
      return;
    }

    // Execute shell command inside container
    this.executeShellCommand(command);
  }

  executeQuickCommand(command: string): void {
    this.currentCommand = command;
    this.executeCommand();
  }

  private handleLocalCommand(command: string): boolean {
    const cmd = command.toLowerCase().trim();
    
    // Help command
    if (cmd === 'help' || cmd === '--help' || cmd === '-h') {
      this.showHelp();
      return true;
    }

    // Clear commands (Linux style)
    if (cmd === 'clear') {
      this.clearHistory();
      return true;
    }

    // Exit commands (Linux style)
    if (cmd === 'exit' || cmd === 'logout') {
      this.addToHistory({
        command: command,
        output: ['logout'],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // History command (Linux style)
    if (cmd === 'history') {
      const history = this.commandBuffer.slice(0, 20).map((cmd, index) => 
        `  ${index + 1}  ${cmd}`
      );
      this.addToHistory({
        command: command,
        output: history.length > 0 ? history : ['No command history'],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Pwd command (Linux style - show current working directory)
    if (cmd === 'pwd') {
      this.addToHistory({
        command: command,
        output: [`/container/${this.containerId || 'none'}`],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Whoami command (Linux style)
    if (cmd === 'whoami') {
      this.addToHistory({
        command: command,
        output: [`root`],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Date command (Linux style)
    if (cmd === 'date') {
      const now = new Date();
      const linuxDate = now.toUTCString().replace('GMT', 'UTC');
      this.addToHistory({
        command: command,
        output: [linuxDate],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Echo command (Linux style)
    if (cmd.startsWith('echo ')) {
      const text = command.substring(5);
      this.addToHistory({
        command: command,
        output: [text],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Uname command (Linux style)
    if (cmd === 'uname' || cmd === 'uname -a') {
      this.addToHistory({
        command: command,
        output: [
          'Linux container-host 5.15.90.1-microsoft-standard-WSL2 x86_64 GNU/Linux'
        ],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Env command (Linux style)
    if (cmd === 'env') {
      this.addToHistory({
        command: command,
        output: [
          'HOSTNAME=container-host',
          'PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin',
          'HOME=/root',
          'USER=root',
          'SHELL=/bin/bash',
          `CONTAINER_ID=${this.containerId || 'none'}`
        ],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Ls command (Linux style - basic directory listing)
    if (cmd === 'ls') {
      this.addToHistory({
        command: command,
        output: [
          'bin  boot  dev  etc  home  lib  lib64  media  mnt  opt  proc  root  run  sbin  srv  sys  tmp  usr  var'
        ],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Ps command (Linux style - process list)
    if (cmd === 'ps' || cmd === 'ps aux') {
      this.addToHistory({
        command: command,
        output: [
          'USER       PID %CPU %MEM    VSZ   RSS TTY      STAT START   TIME COMMAND',
          'root         1  0.0  0.1   4636  1584 ?        Ss   00:00   0:00 /bin/bash',
          'root        15  0.0  0.0   4636   568 ?        S    00:00   0:00 ps aux'
        ],
        success: true,
        timestamp: new Date()
      });
      return true;
    }

    // Not a local command - will be sent to container
    return false;
  }

  private executeShellCommand(command: string): void {
    // Add command to history immediately
    const entry: CommandEntry = {
      command: command,
      output: ['Executing...'],
      success: true,
      timestamp: new Date()
    };
    this.commandHistory.push(entry);

    // Execute command inside container via Docker API
    this.dockerService.executeCommandInContainer(this.containerId, command).subscribe({
      next: (response) => {
        const lastEntry = this.commandHistory[this.commandHistory.length - 1];
        if (response.success) {
          lastEntry.output = response.output.split('\n').filter((line: string) => line.trim());
          lastEntry.success = true;
        } else {
          lastEntry.output = [`Error: ${response.error}`];
          lastEntry.success = false;
        }
        this.scrollToBottom();
      },
      error: (error) => {
        const lastEntry = this.commandHistory[this.commandHistory.length - 1];
        lastEntry.output = [`Error executing command: ${error.message}`];
        lastEntry.success = false;
        this.scrollToBottom();
      }
    });
  }

  private showHelp(): void {
    const helpEntry: CommandEntry = {
      command: 'help',
      output: [
        'SetuDockPK Linux Container CLI Help',
        '',
        'Local Linux Commands (instant execution):',
        '  help, --help, -h         - Show this help message',
        '  clear                    - Clear terminal screen',
        '  exit, logout             - Exit CLI session',
        '  history                  - Show command history',
        '  date                     - Show current date/time (UTC)',
        '  echo <text>              - Echo text to stdout',
        '  pwd                      - Print working directory',
        '  whoami                   - Show current user',
        '  uname, uname -a          - Show system information',
        '  env                      - Show environment variables',
        '  ls                       - List directory contents',
        '  ps, ps aux               - Show running processes',
        '',
        'Container Commands (executed in container):',
        '  ls -la                   - List files with details',
        '  cd <directory>           - Change directory',
        '  cat <file>               - Display file contents',
        '  mkdir <dir>              - Create directory',
        '  rm <file>                - Remove file',
        '  touch <file>             - Create empty file',
        '  chmod <mode> <file>      - Change file permissions',
        '  grep <pattern> <file>    - Search text in file',
        '  find <path> -name <name> - Find files',
        '',
        'Navigation:',
        '  ↑/↓ arrows             - Navigate command history',
        '  Enter                  - Execute command',
        '  Tab                    - Command completion (future)',
        '',
        `Container: ${this.containerId ? this.containerId.slice(0, 12) : '[none selected]'}`,
        'Shell: /bin/bash',
        'OS: Linux (WSL2)'
      ],
      success: true,
      timestamp: new Date()
    };
    this.commandHistory.push(helpEntry);
    this.scrollToBottom();
  }

  navigateHistory(direction: number): void {
    if (this.commandBuffer.length === 0) return;

    this.historyIndex += direction;
    
    if (this.historyIndex < 0) {
      this.historyIndex = 0;
    } else if (this.historyIndex >= this.commandBuffer.length) {
      this.historyIndex = this.commandBuffer.length - 1;
    }

    if (this.commandBuffer[this.historyIndex]) {
      this.currentCommand = this.commandBuffer[this.historyIndex];
    }
  }

  clearHistory(): void {
    this.commandHistory = [];
    this.addWelcomeMessage();
  }

  private showError(message: string): void {
    const errorEntry: CommandEntry = {
      command: 'error',
      output: [message],
      success: false,
      timestamp: new Date()
    };
    this.commandHistory.push(errorEntry);
    this.scrollToBottom();
  }

  private addToHistory(entry: CommandEntry): void {
    this.commandHistory.push(entry);
    this.scrollToBottom();
  }

  private scrollToBottom(): void {
    setTimeout(() => {
      if (this.terminal) {
        this.terminal.nativeElement.scrollTop = this.terminal.nativeElement.scrollHeight;
      }
    }, 100);
  }
}
