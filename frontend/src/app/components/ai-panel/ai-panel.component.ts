import { Component, OnInit, ViewChild, ElementRef, AfterViewChecked } from '@angular/core';
import { DockerService } from '../../services/docker.service';

interface ChatMessage {
  id: string;
  sender: 'user' | 'ai';
  text: string;
  timestamp: Date;
}

@Component({
  selector: 'app-ai-panel',
  templateUrl: './ai-panel.component.html',
  styleUrls: ['./ai-panel.component.css']
})
export class AIPanelComponent implements OnInit, AfterViewChecked {
  @ViewChild('chatMessages') chatMessages!: ElementRef;
  @ViewChild('messageInput') messageInput!: ElementRef;

  messages: ChatMessage[] = [];
  currentMessage = '';
  isTyping = false;
  currentTime = new Date();

  constructor(private dockerService: DockerService) {}

  ngOnInit(): void {
    // Update current time every minute
    setInterval(() => {
      this.currentTime = new Date();
    }, 60000);
  }

  ngAfterViewChecked(): void {
    this.scrollToBottom();
  }

  sendMessage(): void {
    if (!this.currentMessage.trim() || this.isTyping) return;

    const userMessage: ChatMessage = {
      id: this.generateId(),
      sender: 'user',
      text: this.currentMessage.trim(),
      timestamp: new Date()
    };

    this.messages.push(userMessage);
    const userInput = this.currentMessage.trim();
    this.currentMessage = '';
    this.isTyping = true;

    // Simulate AI response (in a real app, this would call an AI service)
    setTimeout(() => {
      const aiResponse = this.generateAIResponse(userInput);
      const aiMessage: ChatMessage = {
        id: this.generateId(),
        sender: 'ai',
        text: aiResponse,
        timestamp: new Date()
      };
      this.messages.push(aiMessage);
      this.isTyping = false;
    }, 1500 + Math.random() * 2000); // Random delay between 1.5-3.5 seconds
  }

  sendSuggestion(suggestion: string): void {
    this.currentMessage = suggestion;
    this.sendMessage();
  }

  quickAction(action: string): void {
    let message = '';
    switch (action) {
      case 'containers':
        message = 'Show me all my running containers and their status';
        break;
      case 'logs':
        message = 'Help me analyze container logs for errors';
        break;
      case 'performance':
        message = 'Analyze my container performance and suggest optimizations';
        break;
      case 'cleanup':
        message = 'Help me clean up unused Docker resources';
        break;
      default:
        message = `Help me with ${action}`;
    }
    this.currentMessage = message;
    this.sendMessage();
  }

  onEnterKey(event: Event): void {
    const keyboardEvent = event as KeyboardEvent;
    if (keyboardEvent.key === 'Enter' && !keyboardEvent.shiftKey) {
      keyboardEvent.preventDefault();
      this.sendMessage();
    }
  }

  trackMessage(index: number, message: ChatMessage): string {
    return message.id;
  }

  formatMessage(text: string): string {
    // Basic formatting for code blocks and commands
    return text
      .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
      .replace(/\*(.*?)\*/g, '<em>$1</em>')
      .replace(/`(.*?)`/g, '<code style="background-color: var(--secondary-bg); padding: 2px 6px; border-radius: 4px; font-family: monospace;">$1</code>')
      .replace(/```([\s\S]*?)```/g, '<pre style="background-color: var(--secondary-bg); padding: 12px; border-radius: 8px; overflow-x: auto; margin: 8px 0;"><code>$1</code></pre>')
      .replace(/\n/g, '<br>');
  }

  private generateAIResponse(userInput: string): string {
    const input = userInput.toLowerCase();
    
    // Container management responses
    if (input.includes('container') && input.includes('list')) {
      return `**Container Management Commands:**

To list all containers:
\`\`\`bash
docker ps -a
\`\`\`

To list only running containers:
\`\`\`bash
docker ps
\`\`\`

To get detailed information about a specific container:
\`\`\`bash
docker inspect <container_id>
\`\`\`

Would you like me to help you with any specific container operations?`;
    }

    if (input.includes('log') && input.includes('analyze')) {
      return `**Container Log Analysis:**

To view container logs:
\`\`\`bash
docker logs <container_id>
\`\`\`

To follow logs in real-time:
\`\`\`bash
docker logs -f <container_id>
\`\`\`

To get the last 100 lines:
\`\`\`bash
docker logs --tail 100 <container_id>
\`\`\`

**Common log analysis patterns:**
- Look for ERROR, FATAL, or Exception keywords
- Check for connection timeouts or resource limits
- Monitor memory usage patterns
- Watch for startup/shutdown sequences

What specific issues are you seeing in your logs?`;
    }

    if (input.includes('performance') || input.includes('optimize')) {
      return `**Container Performance Optimization:**

**Resource Monitoring:**
\`\`\`bash
docker stats
\`\`\`

**Memory optimization:**
- Set appropriate memory limits: \`--memory=512m\`
- Monitor memory usage with \`docker stats\`
- Use multi-stage builds to reduce image size

**CPU optimization:**
- Set CPU limits: \`--cpus=1.5\`
- Use \`docker system prune\` regularly
- Optimize Dockerfile layers

**Storage optimization:**
- Clean up unused images: \`docker image prune\`
- Remove unused volumes: \`docker volume prune\`
- Use \`.dockerignore\` files

Would you like specific recommendations for your setup?`;
    }

    if (input.includes('cleanup') || input.includes('clean up')) {
      return `**Docker Cleanup Commands:**

**Remove unused containers:**
\`\`\`bash
docker container prune
\`\`\`

**Remove unused images:**
\`\`\`bash
docker image prune
\`\`\`

**Remove unused volumes:**
\`\`\`bash
docker volume prune
\`\`\`

**Remove unused networks:**
\`\`\`bash
docker network prune
\`\`\`

**Complete cleanup (all unused resources):**
\`\`\`bash
docker system prune -a --volumes
\`\`\`

 **Warning:** The \`-a\` flag removes all unused images, not just dangling ones.

**Safe cleanup routine:**
1. Stop unused containers first
2. Remove specific images you don't need
3. Use \`docker system df\` to check space usage
4. Run \`docker system prune\` for safe cleanup

Need help with a specific cleanup task?`;
    }

    if (input.includes('debug') || input.includes('troubleshoot')) {
      return `**Docker Debugging Commands:**

**Container inspection:**
\`\`\`bash
docker inspect <container_id>
docker exec -it <container_id> /bin/bash
\`\`\`

**Resource monitoring:**
\`\`\`bash
docker stats <container_id>
docker top <container_id>
\`\`\`

**Network debugging:**
\`\`\`bash
docker network ls
docker network inspect <network_name>
\`\`\`

**Volume debugging:**
\`\`\`bash
docker volume ls
docker volume inspect <volume_name>
\`\`\`

**Common issues to check:**
- Container exit codes: \`docker ps -a\`
- Resource limits and usage
- Port mappings and network connectivity
- Volume mounts and permissions

What specific issue are you experiencing?`;
    }

    if (input.includes('best practice') || input.includes('production')) {
      return `**Docker Production Best Practices:**

**Security:**
- Run containers as non-root user
- Use specific image tags, avoid \`latest\`
- Scan images for vulnerabilities
- Limit container capabilities

**Performance:**
- Set resource limits (memory, CPU)
- Use multi-stage builds
- Optimize Dockerfile layers
- Use \`.dockerignore\` files

**Monitoring:**
- Implement health checks
- Use centralized logging
- Monitor resource usage
- Set up alerts for failures

**Maintenance:**
- Regular image updates
- Automated cleanup routines
- Backup strategies for volumes
- Documentation for deployments

**Example production Dockerfile:**
\`\`\`dockerfile
FROM node:18-alpine AS builder
WORKDIR /app
COPY package*.json ./
RUN npm ci --only=production

FROM node:18-alpine AS runtime
RUN addgroup -g 1001 -S nodejs
RUN adduser -S nextjs -u 1001
WORKDIR /app
COPY --from=builder /app/node_modules ./node_modules
COPY . .
USER nextjs
EXPOSE 3000
CMD ["npm", "start"]
\`\`\`

Need specific guidance for your use case?`;
    }

    // Default response
    return `I understand you're asking about "${userInput}". 

I can help you with:
- **Container Management**: Creating, starting, stopping, and removing containers
- **Image Operations**: Building, pulling, and managing Docker images  
- **Performance Monitoring**: Analyzing resource usage and optimization
- **Log Analysis**: Understanding container logs and debugging issues
- **Cleanup Tasks**: Removing unused resources and freeing up space
- **Best Practices**: Security, production deployment, and maintenance

Could you be more specific about what you'd like help with? For example:
- "How do I start a stopped container?"
- "What's causing my container to use so much memory?"
- "How do I clean up old Docker images?"

I'm here to help make your Docker experience smoother! 🐳`;
  }

  private generateId(): string {
    return Date.now().toString(36) + Math.random().toString(36).substr(2);
  }

  private scrollToBottom(): void {
    if (this.chatMessages) {
      const element = this.chatMessages.nativeElement;
      element.scrollTop = element.scrollHeight;
    }
  }
}


