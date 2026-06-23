# Docker Binaries for SetuDockPK

This directory contains Docker binaries that are bundled with the SetuDockPK JAR file for offline deployment.

## Directory Structure

```
binaries/
├── linux-amd64/          # Linux x86_64 binaries
│   ├── docker             # Docker CLI
│   ├── dockerd            # Docker daemon
│   ├── containerd         # Container runtime
│   ├── runc               # OCI runtime
│   ├── nerdctl            # nerdctl CLI (optional)
│   └── tini               # Process supervisor (optional)
└── README.md              # This file
```

## How It Works

1. **Development Mode**: If binaries are not present, the application will create placeholder scripts and attempt to download binaries from the internet during setup.

2. **Production Mode**: If binaries are present in this directory, they will be extracted from the JAR and used directly, enabling offline deployment.

## Adding Binaries

### Automatic Download (Recommended)
The application automatically downloads binaries using Java when they're not bundled:

-  **Robust HTTP client** with proper headers and error handling
-  **Progress tracking** with real-time updates in the UI
-  **Automatic retry** on network failures
-  **Cross-platform** - works on any OS with Java
-  **No batch scripts** - pure Java implementation

### Manual Bundling (Optional for Offline Deployment)
For offline deployment, manually place binaries in `linux-amd64/`:

- **Docker**: https://download.docker.com/linux/static/stable/x86_64/
- **Containerd**: https://github.com/containerd/containerd/releases  
- **runc**: https://github.com/opencontainers/runc/releases

## Binary Versions

The application is tested with these versions:
- Docker: 24.0.7
- Containerd: 1.7.8  
- runc: 1.1.9
- nerdctl: 1.6.2 (optional)
- tini: 0.19.0 (optional)

## Notes

- Binaries must be Linux x86_64 format
- All binaries should be executable
- The JAR size will increase significantly when binaries are bundled
- For development, placeholders work fine and the app will download what it needs
