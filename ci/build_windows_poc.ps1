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
$experience = Get-ChildItem (Join-Path $repo 'platform/experience/src/main/java') -Filter '*.java' -Recurse
if ($experience.Count -lt 2) { throw 'Shared Experience sources missing' }
$sourcePaths = @($core.FullName) + @($experience.FullName) + @($poc.FullName)
& javac --release 17 -encoding UTF-8 -d $classes @sourcePaths
if ($LASTEXITCODE -ne 0) { throw 'JDK 17 compilation failed.' }
$catalogs = Join-Path $repo 'kl7-gpu-system-app/app/src/main/assets'
$icon = Join-Path $buildRoot 'POSTLAIN.ico'
python (Join-Path $repo 'ci/windows_icon.py') (Join-Path $repo 'appicon/appicon.png') $icon
if ($LASTEXITCODE) { throw 'Canonical icon conversion failed' }
$sequence = if ($env:GITHUB_RUN_NUMBER) { $env:GITHUB_RUN_NUMBER } else { '0' }
[IO.File]::WriteAllText((Join-Path $classes 'postlain-sequence.txt'), $sequence)
$commit = if ($env:GITHUB_SHA) { $env:GITHUB_SHA } else { 'development' }
Set-Content -LiteralPath (Join-Path $classes 'postlain-build.txt') -Value $commit -Encoding utf8
Copy-Item -LiteralPath (Join-Path $repo 'appicon/appicon.png') -Destination (Join-Path $classes 'postlain-brand.png')
New-Item -ItemType Directory -Force -Path (Join-Path $classes "postlain-audio") | Out-Null
Copy-Item (Join-Path $repo "kl7-gpu-system-app/app/src/main/res/raw/*.wav") (Join-Path $classes "postlain-audio")
& jar --create --file $jar -C $classes . -C $catalogs lingua
if ($LASTEXITCODE -ne 0) { throw 'POC JAR packaging failed.' }
$jpackageArgs = @('--type', 'app-image', '--dest', $dist, '--name', 'POSTLAIN-Platform-POC',
  '--input', $jars, '--main-jar', 'postlain-windows-poc.jar',
  '--icon', $icon, '--main-class', 'com.postlain.windows.WindowsPoc', '--app-version', '0.5.0', '--vendor', 'POSTLAIN')
& jpackage @jpackageArgs
if ($LASTEXITCODE -ne 0) { throw 'jpackage app-image creation failed.' }
$exe = Join-Path $dist 'POSTLAIN-Platform-POC/POSTLAIN-Platform-POC.exe'
if (-not (Test-Path -LiteralPath $exe)) { throw 'Packaged Windows launcher was not created.' }
$native = Join-Path $buildRoot 'xinput'
& cmake -S (Join-Path $repo 'platform/windows-poc/native') -B $native -A x64
if ($LASTEXITCODE) { throw 'Controller bridge configuration failed' }
& cmake --build $native --config Release
if ($LASTEXITCODE) { throw 'Controller bridge compilation failed' }
Copy-Item -LiteralPath (Join-Path $native 'Release/postlain_input.dll') -Destination (Join-Path (Split-Path $exe) 'app')
$cinema = Join-Path (Split-Path $exe) 'app/cinema'
& dotnet build (Join-Path $repo 'platform/windows-poc/player/PostlainCinema.csproj') -c Release -o $cinema
if ($LASTEXITCODE) { throw 'Cinema player compilation failed' }
$player = Join-Path $cinema 'PostlainCinema.exe'
if (!(Test-Path $player) -or !(Test-Path (Join-Path $cinema 'web/player.html'))) { throw 'Cinema player package incomplete' }
Copy-Item -LiteralPath (Join-Path $repo 'appicon/appicon.png') -Destination (Join-Path $cinema 'postlain-brand.png')
$auraTest = Start-Process $player -ArgumentList @('--shell-fixture', ('"' + $buildRoot + '"')) -PassThru
if (!$auraTest.WaitForExit(30000)) { $auraTest.Kill(); throw 'AURA renderer fixture timed out' }
if ($auraTest.ExitCode -ne 0) { $fixtureError = Join-Path $buildRoot 'window-aura-fixture-error.txt'; if (Test-Path $fixtureError) { Get-Content $fixtureError | Write-Host }; throw 'AURA renderer fixture failed' }
foreach ($section in @('home','cinema','library','system','search-keyboard','cinema-locked','home-empty','control-center','home-selected','library-large','library-favorites','pc-info','home-4k-layout','library-ultrawide-layout')) {
  $file = Join-Path $buildRoot "window-aura-$section.png"
  if (!(Test-Path $file) -or (Get-Item $file).Length -lt 10000) { throw "Missing AURA screenshot: $section" }
}
$bridgeTest = Start-Process $exe -ArgumentList '--aura-check' -PassThru
if (!$bridgeTest.WaitForExit(40000)) { $bridgeTest.Kill(); throw 'AURA bridge timed out' }
if ($bridgeTest.ExitCode -ne 0) { throw 'AURA bridge test failed' }
$playerTest = Start-Process $player -ArgumentList '--self-test' -Wait -PassThru
if ($playerTest.ExitCode -ne 0) { throw 'Cinema player startup test failed' }
$continuum = Join-Path (Split-Path $exe) 'app/continuum'
New-Item -ItemType Directory -Force -Path $continuum | Out-Null
Copy-Item (Get-Command gh.exe).Source (Join-Path $continuum 'gh.exe')
$roots = & gh attestation trusted-root
if ($LASTEXITCODE -ne 0 -or !$roots) { throw 'Trusted root retrieval failed' }
$roots | Set-Content (Join-Path $continuum 'trusted_root.jsonl') -Encoding utf8
Copy-Item $icon (Join-Path (Split-Path $exe) 'POSTLAIN.ico')

$timer = [System.Diagnostics.Stopwatch]::StartNew()
$process = Start-Process -FilePath $exe -ArgumentList @('--smoke-test', ('"' + $report + '"')) -PassThru -Wait
$timer.Stop()
if ($process.ExitCode -ne 0) { throw "Packaged POC exited with code $($process.ExitCode)." }
if (-not (Test-Path -LiteralPath $report)) { throw 'Packaged POC did not write its smoke report.' }
$smoke = Get-Content -Raw -LiteralPath $report
if ($smoke -notmatch 'POSTLAIN_WINDOWS_POC=PASS' -or $smoke -notmatch 'platform=windows' -or $smoke -notmatch 'runtime_state=STARTED' -or $smoke -notmatch 'offline_experience=PASS' -or $smoke -notmatch 'core_proplus=PASS' -or $smoke -notmatch 'core_proplus_final_state=STOPPED' -or $smoke -notmatch 'windows_discovery=PASS' -or $smoke -notmatch 'local_media_index=PASS') {
  throw "Unexpected smoke report: $smoke"
}
$bytes = (Get-ChildItem -LiteralPath (Join-Path $dist 'POSTLAIN-Platform-POC') -File -Recurse | Measure-Object -Property Length -Sum).Sum
@($smoke.TrimEnd(), "launcher_cold_start_ms=$($timer.ElapsedMilliseconds)", "app_image_bytes=$bytes") |
  Set-Content -LiteralPath $evidence -Encoding utf8
Write-Host $smoke
Write-Host "launcher_cold_start_ms=$($timer.ElapsedMilliseconds)"
Write-Host "app_image_bytes=$bytes"
Write-Host "windows_exe=$exe"

$screen = Join-Path $buildRoot 'window-check.png'
$windowCheck = Start-Process -FilePath $exe -ArgumentList @('--window-check', ('"' + $screen + '"')) -PassThru
if (-not $windowCheck.WaitForExit(30000)) {
  $windowCheck.Kill()
  throw 'Closing the preview window did not stop the process in 30 seconds'
}
if ($windowCheck.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $screen)) { throw 'Window render or navigation failed' }

foreach ($section in @('home', 'cinema', 'library', 'system', 'fullscreen')) {
  if (-not (Test-Path -LiteralPath (Join-Path $buildRoot "window-$section.png"))) { throw "Missing UI snapshot: $section" }
}
