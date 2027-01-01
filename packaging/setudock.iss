; SetuDock Windows installer (Inno Setup 6.3+)
;
; Built by `gradlew packageInstaller` (or the GitHub release workflow), which first creates the
; app image with jpackage (SetuDock.exe + bundled Java runtime) and then runs:
;   ISCC /DAppVersion=1.0.0 /DSourceDir=<app image> /DOutputDir=<dist> packaging\setudock.iss
;
; Installs per user (no admin prompt) into %LOCALAPPDATA%\Programs\SetuDock.

#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#ifndef SourceDir
  #define SourceDir "..\build\jpackage\SetuDock"
#endif
#ifndef OutputDir
  #define OutputDir "..\build\dist"
#endif

#define AppName "SetuDock"
#define AppExe "SetuDock.exe"

[Setup]
; Never change AppId: Windows uses it to recognise upgrades of the same app
AppId={{8C509320-AD94-4A83-8ADB-6BDCFFC1F9FB}
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} {#AppVersion}
AppPublisher=SetuDock
DefaultDirName={autopf}\{#AppName}
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.19041
OutputDir={#OutputDir}
OutputBaseFilename=SetuDock-Setup-{#AppVersion}
SetupIconFile=setudock.ico
UninstallDisplayIcon={app}\{#AppExe}
UninstallDisplayName={#AppName}
WizardStyle=modern
Compression=lzma2/max
SolidCompression=yes
; Close a running SetuDock before upgrading/uninstalling
CloseApplications=force
RestartApplications=no

[Tasks]
Name: "desktopicon"; Description: "Create a &desktop shortcut"; GroupDescription: "Shortcuts:"
Name: "autostart"; Description: "Start SetuDock when I sign in to Windows (runs in the tray)"; GroupDescription: "Startup:"; Flags: unchecked

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{group}\{#AppName} (troubleshooting console)"; Filename: "{app}\SetuDock-console.exe"
Name: "{group}\Uninstall {#AppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "{#AppName}"; ValueData: """{app}\{#AppExe}"" --background"; Flags: uninsdeletevalue; Tasks: autostart

[Run]
Filename: "{app}\{#AppExe}"; Description: "Launch {#AppName} now"; Flags: postinstall nowait skipifsilent

[UninstallRun]
; Stop the app and the Docker engine VM so files aren't in use
Filename: "{sys}\taskkill.exe"; Parameters: "/IM {#AppExe} /F"; Flags: runhidden; RunOnceId: "StopSetuDock"
Filename: "{sys}\wsl.exe"; Parameters: "--terminate SetuDockPK"; Flags: runhidden skipifdoesntexist; RunOnceId: "StopEngine"

[Code]
function WslInstalled(): Boolean;
begin
  Result := FileExists(ExpandConstant('{sys}\wsl.exe'));
end;

function InitializeSetup(): Boolean;
begin
  Result := True;
  if not WslInstalled() then
  begin
    Result := SuppressibleMsgBox('SetuDock needs the Windows Subsystem for Linux (WSL2), which was not found.' + #13#10#13#10 +
      'You can install SetuDock now and enable WSL afterwards (run "wsl --install" in an ' +
      'Administrator terminal and restart Windows).' + #13#10#13#10 + 'Continue installing?',
      mbConfirmation, MB_YESNO, IDYES) = IDYES;
  end;
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  ResultCode: Integer;
begin
  if CurUninstallStep = usPostUninstall then
  begin
    { Docker data lives in SetuDock's own WSL distro. Keep it unless the user says otherwise;
      a silent uninstall (/VERYSILENT /SUPPRESSMSGBOXES) always keeps it. }
    if SuppressibleMsgBox('Also delete SetuDock''s Docker data (all images, containers and volumes) and its settings?' + #13#10#13#10 +
        'This cannot be undone. Choose No to keep them for a future reinstall.',
        mbConfirmation, MB_YESNO or MB_DEFBUTTON2, IDNO) = IDYES then
    begin
      Exec(ExpandConstant('{sys}\wsl.exe'), '--unregister SetuDockPK', '', SW_HIDE, ewWaitUntilTerminated, ResultCode);
      DelTree(ExpandConstant('{localappdata}\SetuDock'), True, True, True);
      DelTree(ExpandConstant('{%USERPROFILE}\.setudock'), True, True, True);
    end;
  end;
end;
