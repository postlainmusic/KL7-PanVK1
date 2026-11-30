$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$buildRoot = Join-Path $repo 'build/windows-poc'
$classes = Join-Path $buildRoot 'classes'
$jars = Join-Path $buildRoot 'input'
$dist = Join-Path $buildRoot 'dist'
$jar = Join-Path $jars 'postlain-windows-poc.jar'
$report = Join-Path $buildRoot 'smoke-report.txt'
$evidence = Join-Path $buildRoot 'phase03-evidence.txt'
New-Item -ItemType Directory -Force -Path $classes, $jars, $dist | Out-Null
$core = Get-ChildItem (Join-Path $repo 'platform/core/src/main/java') -Filter '*.java' -Recurse
$poc = Get-ChildItem (Join-Path $repo 'platform/windows-poc/src/main/java') -Filter '*.java' -Recurse
if ($core.Count -lt 10 -or $poc.Count -lt 2) { throw 'Universal Core or Windows POC sources are incomplete.' }
$sourcePaths = @($core.FullName) + @($poc.FullName)
& javac --release 17 -encoding UTF-8 -d $classes @sourcePaths
if ($LASTEXITCODE -ne 0) { throw 'JDK 17 compilation failed.' }
& jar --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'POC JAR packaging failed.' }
$jpackageArgs = @('--type', 'app-image', '--dest', $dist, '--name', 'POSTLAIN-Platform-POC',
  '--input', $jars, '--main-jar', 'postlain-windows-poc.jar',
  '--main-class', 'com.postlain.windows.WindowsPoc', '--app-version', '0.3.0', '--vendor', 'POSTLAIN')
& jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw 'jpackage app-image creation failed.' }
$exe = Join-Path $dist 'POSTLAIN-Platform-POC/POSTLAIN-Platform-POC.exe'
if (-not (Test-Path -LiteralPath $exe)) { throw 'Packaged Windows launcher was not created.' }
$closeReport = Join-Path $buildRoot 'window-close-report.txt'
Remove-Item -LiteralPath $closeReport -ErrorAction SilentlyContinue
$windowProcess = Start-Process -FilePath $exe -ArgumentList @('--verify-window-close', ('"' + $closeReport + '"')) -PassThru
try {
  $deadline = [DateTime]::UtcNow.AddSeconds(20)
  do {
    Start-Sleep -Milliseconds 100
    $windowProcess.Refresh()
    if ($windowProcess.HasExited) { throw 'POC exited before opening its window.' }
  } until ($windowProcess.MainWindowHandle -ne [IntPtr]::Zero -or [DateTime]::UtcNow -ge $deadline)
  if (-not $windowProcess.CloseMainWindow()) { throw 'Could not send the Windows close event.' }
  if (-not $windowProcess.WaitForExit(10000)) { throw 'POC stayed alive after closing its window.' }
  if ($windowProcess.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $closeReport) -or
      (Get-Content -Raw -LiteralPath $closeReport) -ne 'STOPPED') {
    throw 'Closing the window did not stop the core and exit cleanly.'
  }
  Write-Host 'WINDOW_CLOSE_PROCESS_EXIT=PASS'
} finally {
  if (-not $windowProcess.HasExited) { Stop-Process -Id $windowProcess.Id -Force }
  $windowProcess.Dispose()
}
$timer = [System.Diagnostics.Stopwatch]::StartNew()
$process = Start-Process -FilePath $exe -ArgumentList @('--smoke-test', $report) -PassThru -Wait
$timer.Stop()
if ($process.ExitCode -ne 0) { throw "Packaged POC exited with code $($process.ExitCode)." }
if (-not (Test-Path -LiteralPath $report)) { throw 'Packaged POC did not write its smoke report.' }
$smoke = Get-Content -Raw -LiteralPath $report
if ($smoke -notmatch 'POSTLAIN_WINDOWS_POC=PASS' -or $smoke -notmatch 'platform=windows' -or $smoke -notmatch 'runtime_state=STARTED') {
  throw "Unexpected smoke report: $smoke"
}
$bytes = (Get-ChildItem -LiteralPath (Join-Path $dist 'POSTLAIN-Platform-POC') -File -Recurse | Measure-Object -Property Length -Sum).Sum
@($smoke.TrimEnd(), 'WINDOW_CLOSE_PROCESS_EXIT=PASS', "launcher_cold_start_ms=$($timer.ElapsedMilliseconds)", "app_image_bytes=$bytes") |
  Set-Content -LiteralPath $evidence -Encoding utf8
Write-Host $smoke
Write-Host "launcher_cold_start_ms=$($timer.ElapsedMilliseconds)"
Write-Host "app_image_bytes=$bytes"
Write-Host "windows_exe=$exe"
