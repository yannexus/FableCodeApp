#requires -Version 7.0
<#
.SYNOPSIS
  Runs the standalone GUI reproducer (Repro.java + ReproApp.java).

.DESCRIPTION
  Builds a small JavaFX application that shows a conversation column with a
  collapsed "agent activity" summary row. For every case it performs the two
  clicks that crashed the product: expand the summary row, then expand the tool
  row's multi-line detail, letting the toolkit pulse do the layout in between.

  Before every expansion the case text is written to <out>\current-case.txt and a
  line is appended to <out>\repro.log, so a hard JVM crash leaves the offending
  text on disk. The script prints the last case after the JVM exits.

.EXAMPLE
  pwsh -File run-repro.ps1
  pwsh -File run-repro.ps1 -Mode session
  pwsh -File run-repro.ps1 -Mode matrix -Burst 3 -Probe
  pwsh -File run-repro.ps1 -Manual
#>
[CmdletBinding()]
param(
  # matrix = synthetic tool output; session = recorded session strings; both = both.
  [ValidateSet('both', 'matrix', 'session')]
  [string]$Mode = 'matrix',

  # Session snapshot to replay. Defaults to the newest one under ~/.fablecode.
  [string]$Session = '',

  # Replay the exact strings the tool rows show: every "detailLines" array of the
  # session, joined with "\n" — the label that is measured when the group expands.
  # Without this switch the whole session JSON's strings are replayed instead.
  [switch]$SessionDetail,

  # Case file (one case per line, \n \t \\ \uXXXX escapes). Optional.
  [string]$Cases = '',

  # First case index, for bisecting after a crash.
  [int]$Start = 0,

  # How many cases to run from -Start; 1 runs a single case in a fresh JVM.
  [int]$Count = 0,

  # Expand / expand-detail / collapse cycles per case.
  [int]$Burst = 1,

  # Pulses to stay expanded before collapsing.
  [int]$Dwell = 4,

  # Also call prefWidth / prefHeight directly after the detail expands.
  [switch]$Probe,

  # Do not auto-run; click the summary row yourself (1 = group, 2 = detail, 3 = next).
  [switch]$Manual,

  # KB of short-lived junk allocated before every pulse (0 = off).
  [int]$Gc = 0,

  # CSS font family list (the application uses JetBrains Mono for this label).
  [string]$Font = 'JetBrains Mono',

  # CSS font size in px (the application's code font is 14).
  [double]$Size = 14,

  # -fx-font-smoothing-type for the whole scene; the application writes lcd.
  [string]$Smoothing = 'lcd',

  # Loaded with Font.loadFont so the shaped font resource matches the application.
  [string]$FontFile = '',

  # Clear the font factory cache before every case (fresh PrismFontFile each shape).
  [switch]$ColdFont,

  # Scene width (conversation column width).
  [int]$Width = 760,

  # Output directory for repro.log / current-case.txt.
  [string]$Out = '',

  # JDK home or the java executable to use. Defaults to the app runtime, then PATH.
  [string]$Jdk = '',

  # Directory holding the JavaFX jars (the app-image "app" directory).
  [string]$FxDir = ''
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$repo = (Resolve-Path (Join-Path $root '..\..')).Path
if (-not $Out) { $Out = Join-Path $root 'out' }
New-Item -ItemType Directory -Force -Path $Out | Out-Null

if (-not $FontFile) {
  $bundled = Join-Path $repo 'app\src\main\resources\fonts\jetbrains-mono\JetBrainsMono-Regular.ttf'
  if (Test-Path $bundled) { $FontFile = $bundled }
}

function Resolve-Java([string]$hint, [string]$tool) {
  if ($hint) {
    if (Test-Path (Join-Path $hint "bin\$tool.exe")) { return (Join-Path $hint "bin\$tool.exe") }
    if (Test-Path $hint) { return $hint }
  }
  $runtime = Join-Path $repo 'dist\FableCode\runtime\bin'
  if (Test-Path (Join-Path $runtime "$tool.exe")) { return (Join-Path $runtime "$tool.exe") }
  $found = Get-Command $tool -ErrorAction SilentlyContinue
  if ($found) { return $found.Source }
  throw "$tool not found. Pass -Jdk <jdk home> (a full JDK is required for javac)."
}

function Resolve-FxJars([string]$hint) {
  $candidates = @()
  if ($hint) { $candidates += $hint }
  $candidates += @(
    (Join-Path $repo 'dist\FableCode\app'),
    (Join-Path $env:LOCALAPPDATA 'Programs\FableCode\app'),
    (Join-Path $env:LOCALAPPDATA 'FableCode\app'),
    (Join-Path $env:ProgramFiles 'FableCode\app')
  )
  foreach ($dir in $candidates) {
    if ($dir -and (Test-Path $dir)) {
      $win = @(Get-ChildItem $dir -Filter 'javafx-*-win.jar' -ErrorAction SilentlyContinue)
      if ($win.Count -ge 3) { return @($win | ForEach-Object { $_.FullName }) }
    }
  }
  $m2 = Join-Path $env:USERPROFILE '.m2\repository\org\openjfx'
  if (Test-Path $m2) {
    $jars = @(Get-ChildItem $m2 -Recurse -Filter 'javafx-*-win.jar' -ErrorAction SilentlyContinue |
      Where-Object { $_.FullName -match '27\.0\.1' })
    if ($jars.Count -ge 3) { return @($jars | ForEach-Object { $_.FullName }) }
  }
  throw 'JavaFX jars not found. Pass -FxDir <app dir containing javafx-*-win.jar>.'
}

$java = Resolve-Java $Jdk 'java'
$javac = Resolve-Java $Jdk 'javac'
$fxJars = Resolve-FxJars $FxDir
$classPath = ($fxJars -join ';')

$classes = Join-Path $Out 'classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = @(Get-ChildItem $root -Filter '*.java' | ForEach-Object { $_.FullName })
Write-Host "javac : $javac"
Write-Host "java  : $java"
Write-Host "javafx: $($fxJars.Count) jars"
& $javac -encoding UTF-8 -cp $classPath -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "compilation failed ($LASTEXITCODE)" }

if (-not $Session -and $Mode -ne 'matrix') {
  $sessions = Join-Path $env:USERPROFILE '.fablecode\data\sessions'
  if (Test-Path $sessions) {
    $Session = (Get-ChildItem $sessions -Filter '*.json' | Sort-Object LastWriteTime |
      Select-Object -Last 1).FullName
  }
}

$reproArgs = @()
$sessionSwitch = if ($SessionDetail) { '--session-detail' } else { '--session' }
switch ($Mode) {
  'matrix' { $reproArgs += '--matrix' }
  'session' { $reproArgs += @($sessionSwitch, $Session) }
  'both' { $reproArgs += @('--matrix', $sessionSwitch, $Session) }
}
if ($Cases) { $reproArgs += @('--file', $Cases) }
$reproArgs += @('--out', $Out, '--start', $Start, '--burst', $Burst, '--dwell', $Dwell,
  '--width', $Width, '--font', $Font, '--size', $Size, '--smoothing', $Smoothing)
if ($Count -gt 0) { $reproArgs += @('--count', $Count) }
if ($Gc -gt 0) { $reproArgs += @('--gc', $Gc) }
if ($FontFile) { $reproArgs += @('--fontfile', $FontFile) }
if ($Probe) { $reproArgs += '--probe' }
if ($Manual) { $reproArgs += '--manual' }
if ($ColdFont) { $reproArgs += '--cold-font' }

Write-Host ''
Write-Host "font   : $Font $Size px $Smoothing  $FontFile"
Write-Host "session: $Session"
Write-Host "out    : $Out"
Write-Host 'If the JVM dies, the text that killed it is in current-case.txt.'
Write-Host ''

$env:JAVA_TOOL_OPTIONS = $null
Remove-Item Env:JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue
& $java -cp "$classes;$classPath" Repro @reproArgs
$code = $LASTEXITCODE

$log = Join-Path $Out 'repro.log'
$case = Join-Path $Out 'current-case.txt'
Write-Host ''
Write-Host "exit code: $code"
if (Test-Path $log) {
  Write-Host '--- last log lines ---'
  Get-Content $log -Encoding UTF8 -Tail 8 | ForEach-Object { Write-Host $_ }
}
if ($code -ne 0 -and (Test-Path $case)) {
  Write-Host ''
  Write-Host "CRASH LIKELY. Attach these files:" -ForegroundColor Yellow
  Write-Host "  $case"
  Write-Host "  $log"
  Write-Host '  the newest hs_err_pid*.mdmp / hs_err_pid*.log'
  Write-Host ''
  Write-Host 'Then bisect with: pwsh -File run-repro.ps1 -Start <case number>'
}
