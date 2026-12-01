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
const
  SYNCHRONIZE = $00100000;
  WAIT_OBJECT_0 = 0;
function OpenProcess(Access: LongWord; Inherit: Boolean; PID: LongWord): LongWord;
  external 'OpenProcess@kernel32.dll stdcall';
function WaitForSingleObject(Handle: LongWord; Milliseconds: LongWord): LongWord;
  external 'WaitForSingleObject@kernel32.dll stdcall';
function CloseHandle(Handle: LongWord): Boolean;
  external 'CloseHandle@kernel32.dll stdcall';

function InitializeSetup(): Boolean;
var PID: Integer; H: LongWord;
begin
  Result := True;
  PID := StrToIntDef(ExpandConstant('{param:POSTLAINPID|0}'), 0);
  if PID > 0 then begin
    H := OpenProcess(SYNCHRONIZE, False, PID);
    if H <> 0 then begin
      Result := WaitForSingleObject(H, 30000) = WAIT_OBJECT_0;
      CloseHandle(H);
      if not Result then Log('POSTLAIN: previous process did not exit');
    end;
  end;
end;

function IsContinuumUpdate: Boolean;
begin
  Result := ExpandConstant('{param:POSTLAINUPDATE|0}') = '1';
end;
