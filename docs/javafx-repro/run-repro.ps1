#requires -Version 7.0
<#
.SYNOPSIS
  Runs the JavaFX DirectWrite glyph-offset crash reproducer (Repro.java).

.DESCRIPTION
  Compiles Repro.java, then replays texts through the exact node chain of the
  tool-detail row (multi-line Label, CSS font family list, horizontal ScrollPane)
  and forces the same pref-height layout pass that appears in the crash stack.

  Before every case the text is written to <out>\current-case.txt and a line is
  appended to <out>\repro.log, so a hard JVM crash leaves the offending text on
  disk. The script prints the last case after the JVM exits.

.EXAMPLE
  pwsh -File run-repro.ps1
  pwsh -File run-repro.ps1 -Mode session
  pwsh -File run-repro.ps1 -Mode matrix -Repeat 3
  pwsh -File run-repro.ps1 -Jdk "C:\Program Files\Java\jdk-25" -FxDir "C:\Program Files\FableCode\app"
#>
[CmdletBinding()]
param(
  # matrix = synthetic characters; session = recorded session texts; both = both.
  [ValidateSet('both', 'matrix', 'session')]
  [string]$Mode = 'both',

  # Session snapshot to replay. Defaults to the newest one under ~/.fablecode.
  [string]$Session = '',

  # Case file (one case per line, \n \t \\ \uXXXX escapes). Optional.
  [string]$Cases = '',

  # First case index, for bisecting after a crash.
  [int]$Start = 0,

  # How many cases to run from -Start; 1 runs a single case in a fresh JVM.
  [int]$Count = 0,

  # Renders per case.
  [int]$Repeat = 2,

  # KB of short-lived junk allocated before every layout pass (0 = off). The
  # application was collecting garbage about once a second when it crashed.
  [int]$Gc = 0,

  # CSS font family list, e.g. -Font 'JetBrains Mono' (the application default).
  [string]$Font = '',

  # CSS font size in px, e.g. -Size 14 (the application default).
  [double]$Size = 0,

  # -fx-font-smoothing-type for the whole scene, e.g. lcd (the application default).
  [string]$Smoothing = '',

  # Clear the font factory cache and build a new detail label for every case, so
  # each case shapes with a just-instantiated font resource.
  [switch]$ColdFont,

  # Scene width (chat column width).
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
  # Developer fallback: the local Maven repository.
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
$source = Join-Path $root 'Repro.java'
Write-Host "javac : $javac"
Write-Host "java  : $java"
Write-Host "javafx: $($fxJars.Count) jars"
& $javac -encoding UTF-8 -cp $classPath -d $classes $source
if ($LASTEXITCODE -ne 0) { throw "compilation failed ($LASTEXITCODE)" }

if (-not $Session) {
  $sessions = Join-Path $env:USERPROFILE '.fablecode\data\sessions'
  if (Test-Path $sessions) {
    $Session = (Get-ChildItem $sessions -Filter '*.json' | Sort-Object LastWriteTime |
      Select-Object -Last 1).FullName
  }
}

$reproArgs = @()
switch ($Mode) {
  'matrix' { $reproArgs += '--matrix' }
  'session' { $reproArgs += @('--session', $Session) }
  'both' { $reproArgs += @('--matrix', '--session', $Session) }
}
if ($Cases) { $reproArgs += @('--file', $Cases) }
$reproArgs += @('--out', $Out, '--start', $Start, '--repeat', $Repeat, '--width', $Width)
if ($Count -gt 0) { $reproArgs += @('--count', $Count) }
if ($Gc -gt 0) { $reproArgs += @('--gc', $Gc) }
if ($Font) { $reproArgs += @('--font', $Font) }
if ($Size -gt 0) { $reproArgs += @('--size', $Size) }
if ($Smoothing) { $reproArgs += @('--smoothing', $Smoothing) }
if ($ColdFont) { $reproArgs += '--cold-font' }

Write-Host ''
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
  Get-Content $log -Encoding UTF8 -Tail 6 | ForEach-Object { Write-Host $_ }
}
if ($code -ne 0 -and (Test-Path $case)) {
  Write-Host ''
  Write-Host "CRASH LIKELY. Attach these files:" -ForegroundColor Yellow
  Write-Host "  $case"
  Write-Host "  $log"
  Write-Host '  the newest hs_err_pid*.log next to the working directory'
  Write-Host ''
  Write-Host 'Then bisect with: pwsh -File run-repro.ps1 -Start <case number>'
}