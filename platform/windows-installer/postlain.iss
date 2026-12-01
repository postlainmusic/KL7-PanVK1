[Setup]
AppId=POSTLAIN.Windows.Preview
AppName=POSTLAIN
AppVersion=0.5.0
DefaultDirName={localappdata}\POSTLAIN\app
DefaultGroupName=POSTLAIN
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\..\build\windows-poc
OutputBaseFilename=POSTLAIN
Compression=lzma2
SolidCompression=yes
SetupIconFile=..\..\build\windows-poc\POSTLAIN.ico
UninstallDisplayIcon={app}\POSTLAIN.ico
CloseApplications=yes
[Files]
Source: "..\..\build\windows-poc\dist\POSTLAIN-Platform-POC\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
[Icons]
Name: "{group}\POSTLAIN"; Filename: "{app}\POSTLAIN-Platform-POC.exe"; IconFilename: "{app}\POSTLAIN.ico"
Name: "{userdesktop}\POSTLAIN"; Filename: "{app}\POSTLAIN-Platform-POC.exe"; IconFilename: "{app}\POSTLAIN.ico"
[Run]
Filename: "{app}\POSTLAIN-Platform-POC.exe"; Description: "Launch POSTLAIN"; Flags: postinstall nowait skipifsilent
Filename: "{app}\POSTLAIN-Platform-POC.exe"; Flags: nowait runasoriginaluser; Check: IsContinuumUpdate

[Code]
function IsContinuumUpdate: Boolean;
begin
  Result := ExpandConstant('{param:POSTLAINUPDATE|0}') = '1';
end;
