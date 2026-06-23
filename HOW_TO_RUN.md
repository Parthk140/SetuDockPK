
#  How to Run SetuDockPK

## Quick Start (Zero-Setup)

### **Option 1: Windows (Recommended)**
```bash
# 1. Build the Windows GUI EXE (first time)
scripts\build-windows-exe.bat

# 2. Run the EXE (no console window, logs go to logs\setudockpk.log)
SetuDockPK.exe

# That's it! The app will:
# - Download Moby binaries automatically
# - Start WSL2 and Ubuntu if needed
# - Start containerd and dockerd
# - Make Docker API available at tcp://localhost:2375
```

### **Option 2: Linux/macOS**
```bash
# 1. Make script executable
chmod +x run-setudockpk.sh

# 2. Run
./run-setudockpk.sh

# That's it! The script will:
# - Download Moby binaries automatically
# - Build the Java application
# - Setup platform-specific environment
# - Start containerd and dockerd
# - Make Docker API available at tcp://localhost:2375
```

## Manual Steps (If Needed)

### **Step 1: Download Moby Binaries**
```bash
# Windows
scripts\download-binaries.bat

# Linux/macOS
chmod +x scripts/download-binaries.sh
./scripts/download-binaries.sh
```

### **Step 2: Build Java Application**
```bash
# Windows
gradlew.bat build

# Linux/macOS
./gradlew build
```

### **Step 3: Run Application**
```bash
# Windows
java -jar build\libs\setudockpk-*.jar

# Linux/macOS
java -jar build/libs/setudockpk-*.jar
```

## What Happens When You Run

### **Phase 1: Platform Detection**
- **Windows**: Detects WSL2, installs Ubuntu if needed
- **Linux**: Sets up directories and permissions
- **macOS**: Installs Lima and creates VM

### **Phase 2: Binary Preparation**
- Downloads Moby binaries (dockerd, containerd, runc, etc.)
- Copies binaries to platform-specific location
- Sets executable permissions

### **Phase 3: Service Startup**
- Starts containerd with custom configuration
- Waits for containerd socket (`/run/containerd/containerd.sock`)
- Starts dockerd with containerd socket reference
- Waits for Docker socket (`/var/run/docker.sock`)

### **Phase 4: Verification**
- Tests Docker API connectivity
- Verifies all services are running
- Shows status and connection information

## Expected Output

```
========================================
SetuDockPK - Zero-Setup Container Runtime
========================================

 Starting SetuDockPK with zero-setup approach...
🪟 Windows detected - starting Moby in WSL2...
 WSL2 not found, installing...
 Ubuntu not found, installing...
 Setting up WSL2 environment...
 Moby binaries not found. Downloading...
🔽 Downloading Docker static binaries...
 Extracting binaries...
 Binaries downloaded and extracted successfully!
 Starting containerd...
 Containerd started with PID: 1234
 Waiting for containerd to be ready...
 Containerd is ready
 Starting dockerd...
 Dockerd started with PID: 5678
 Waiting for dockerd to be ready...
 Dockerd is ready
🧪 Testing Docker API...
 Docker API (TCP) is working
 SetuDockPK setup verification successful
 SetuDockPK started successfully!
🐳 Docker API available at: tcp://localhost:2375
 Web interface available at: http://localhost:{dynamic-port}
```

## Troubleshooting

### **Common Issues**

#### **1. Java Not Found**
```
 Java is not installed or not in PATH
```
**Solution**: Install Java 11 or higher from [Oracle](https://www.oracle.com/java/technologies/downloads/) or [OpenJDK](https://openjdk.org/)

#### **2. WSL2 Not Available (Windows)**
```
 WSL2 not found, installing...
```
**Solution**: The script will automatically install WSL2, but you may need to restart your computer

#### **3. Permission Denied (Linux)**
```
 Permission denied
```
**Solution**: The script will automatically fix permissions, but you may need to run with sudo

#### **4. Binaries Download Failed**
```
 Failed to download binaries
```
**Solution**: Check your internet connection and try again

### **Manual Recovery**

If the automatic setup fails, you can run the manual setup:

#### **Windows**
```powershell
# Run as Administrator
scripts\setup-windows-wsl2.ps1
```

#### **Linux**
```bash
# Run the manual setup script
chmod +x scripts/start-setudockpk.sh
sudo ./scripts/start-setudockpk.sh start
```

## Verification

### **Check if SetuDockPK is Running**
```bash
# Check processes
ps aux | grep -E "(containerd|dockerd)"

# Check sockets
ls -la /var/run/docker.sock
ls -la /run/containerd/containerd.sock

# Test Docker API
curl http://localhost:2375/version
```

### **Check Logs**
```bash
# Windows
wsl -u root tail -f /var/log/setudockpk/containerd.log
wsl -u root tail -f /var/log/setudockpk/dockerd.log

# Linux
tail -f /var/log/setudockpk/containerd.log
tail -f /var/log/setudockpk/dockerd.log
```

## Next Steps

Once SetuDockPK is running:

1. **Open Web Interface**: use the URL printed in logs (dynamic port)
2. **Use Docker API**: tcp://localhost:2375
3. **Run Containers**: Use any Docker client or the web interface
4. **Monitor Services**: Check logs and status

## Optional: Use setudock.com Locally (Windows)

### **Step 1: Map hostname to localhost**
```powershell
# Run as Administrator
scripts\add-setudock-hosts.ps1
```

### **Step 2: Choose how to avoid typing a port**
- **Run SetuDock on port 80**: set `SERVER_PORT=80` (requires admin).
- **Or use a reverse proxy on port 80/443** that forwards to the dynamic port.

## Support

If you encounter issues:

1. Check the logs in `logs/` directory
2. Verify all prerequisites are installed
3. Try the manual setup scripts
4. Check the troubleshooting section above

---

**SetuDockPK provides a Docker Desktop/Rancher Desktop-like experience with zero manual setup required!** 🎉
