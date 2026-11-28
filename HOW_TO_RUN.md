# How to Run SetuDock

SetuDock runs the Docker engine (containerd + dockerd) inside its own WSL2 distro and gives you
a desktop app to manage it. Windows 10/11 with WSL2 is required.

## For users

1. Unzip `SetuDock-<version>-windows-x64.zip` anywhere (or install it).
2. Run **`SetuDock.exe`**. No Java install is needed; a Java runtime is bundled.

What happens:

- The SetuDock window opens straight away with a "Starting..." screen, then loads the UI.
- Docker starts automatically. On a machine that has never run SetuDock, the first-time WSL
  setup also runs automatically and shows its progress. No button to click.
- A tray icon appears (next to the clock). **Closing the window keeps SetuDock running**, like
  Docker Desktop. Use the tray icon to reopen it, open the logs folder, or **Quit** (which stops
  containers and the Docker engine).
- Launching `SetuDock.exe` again just brings the existing window to the front.
- `SetuDock.exe --background` starts with only the tray icon (useful for "start with Windows").

Using Docker from Windows:

```powershell
docker -H tcp://127.0.0.1:2375 ps
```

SetuDock also sets `DOCKER_HOST=tcp://127.0.0.1:2375` for your user, so new terminals can run
plain `docker ps`.

## For developers

### Build the desktop app

```powershell
.\gradlew.bat packageApp
```

Output: `build\jpackage\SetuDock\SetuDock.exe` (plus `SetuDock-console.exe`, which shows a
console with live logs for troubleshooting). To produce a distributable zip:

```powershell
.\gradlew.bat packageZip
```

Output: `build\dist\SetuDock-1.0.0-windows-x64.zip`.

`packageApp` builds the Angular frontend first (`npm install && npm run build`). If the
frontend is already built in `frontend\dist`, skip that step with `-x buildFrontend`.

Requirements: JDK 17 (includes `jpackage`), Node.js/npm for the frontend.

### Run from source

```powershell
.\gradlew.bat bootRun
```

### Where things live

| What | Location |
|---|---|
| App logs | `%LOCALAPPDATA%\SetuDock\logs\setudock.log` |
| Single-instance lock / port | `%LOCALAPPDATA%\SetuDock\instance.*` |
| WSL setup temp files | `%LOCALAPPDATA%\SetuDock\temp_wsl_setup` |
| WSL distro | `%USERPROFILE%\.setudock\wsl\SetuDockPK` |
| WebView2 data | `%LOCALAPPDATA%\SWT\EBWebView` |
| Engine logs (inside WSL) | `/var/log/containerd.log`, `/var/log/dockerd.log` |

```powershell
wsl -d SetuDockPK -u root tail -f /var/log/dockerd.log
```

## Security model

- The Docker API listens on **127.0.0.1:2375 only** (inside WSL, forwarded to Windows
  localhost by WSL2). It is not reachable from your network.
- The SetuDock UI/API listens on 127.0.0.1 on a random port. Every `/api` call needs a
  per-launch token, and requests with a foreign `Host` or `Origin` are rejected, so websites
  you visit cannot drive it.
- Note: like Docker Desktop's "expose daemon on tcp://localhost:2375" option, any program
  running as your user can reach the Docker API.

## Troubleshooting

- **Window never appears**: run `SetuDock-console.exe` to see startup output. If WebView2 is
  missing, SetuDock falls back to opening the UI in Edge/Chrome app mode.
- **Docker doesn't start**: check `%LOCALAPPDATA%\SetuDock\logs\setudock.log` and
  `/var/log/dockerd.log` inside WSL. Quitting from the tray and starting again restarts the
  engine cleanly.
- **`docker` can't connect after upgrading from an older build**: older builds created a
  `netsh portproxy` rule that now shadows WSL's localhost forwarding. Remove it once from an
  Administrator PowerShell:

  ```powershell
  netsh interface portproxy delete v4tov4 listenport=2375 listenaddress=127.0.0.1
  ```
