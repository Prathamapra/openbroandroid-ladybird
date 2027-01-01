#ifndef AppVersion
  #define AppVersion "1.0.2"
#endif
#ifndef GeckoExe
  #define GeckoExe "firefox.exe"
#endif

[Setup]
AppId={{8D6B8B7C-4F62-4C2B-9A41-9A2D28E5C101}
AppName=openbro
AppVersion={#AppVersion}
AppPublisher=Prathamapra
AppPublisherURL=https://github.com/Prathamapra/openbro
AppSupportURL=https://github.com/Prathamapra/openbro/issues
DefaultDirName={autopf}\openbro
DefaultGroupName=openbro
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
OutputDir=..\..\release-artifacts
OutputBaseFilename=openbro-{#AppVersion}-windows-x64-setup
Compression=lzma2/fast
SolidCompression=yes
WizardStyle=modern
DisableProgramGroupPage=yes
SetupIconFile=..\..\openbro-{#AppVersion}-windows-x64-portable\openbro.ico
UninstallDisplayIcon={app}\openbro.ico

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "..\..\openbro-{#AppVersion}-windows-x64-portable\*"; DestDir: "{app}"; Excludes: "Launch openbro.cmd"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\openbro"; Filename: "{app}\{#GeckoExe}"; Parameters: "--no-remote -profile ""{userappdata}\openbro\profile"""; IconFilename: "{app}\openbro.ico"
Name: "{autodesktop}\openbro"; Filename: "{app}\{#GeckoExe}"; Parameters: "--no-remote -profile ""{userappdata}\openbro\profile"""; IconFilename: "{app}\openbro.ico"; Tasks: desktopicon

[Run]
Filename: "{app}\{#GeckoExe}"; Parameters: "--no-remote -profile ""{userappdata}\openbro\profile"""; Description: "{cm:LaunchProgram,openbro}"; Flags: nowait postinstall skipifsilent
