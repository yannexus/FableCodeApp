#requires -Version 5.1
<#
.SYNOPSIS
  Builds the folder and zip that get attached to the JDK bug report.

.DESCRIPTION
  Copies the reproducer sources, the minimal case, the font and the OpenJFX jars
  into .\send\, writes the reader-facing README.md into it, and zips the result as
  javafx-glyphoffset-repro.zip next to this script.

  send\ is generated: edit the sources here, then rerun this script.

.EXAMPLE
  pwsh -File make-bundle.ps1
  pwsh -File make-bundle.ps1 -FxDir "C:\javafx-sdk-27\lib" -NoZip
#>
[CmdletBinding()]
param(
  # Directory holding javafx-*-win.jar. Defaults to the application's app dir,
  # then a JavaFX SDK next to this script.
  [string]$FxDir = '',

  # Skip the zip step.
  [switch]$NoZip
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$send = Join-Path $root 'send'

function Find-FxDir([string]$hint) {
  $dirs = @()
  if ($hint) { $dirs += $hint }
  $dirs += @(
    (Join-Path $root '..\..\dist\FableCode\app'),
    (Join-Path $root 'lib')
  )
  $sdk = @(Get-ChildItem $root -Directory -Filter 'javafx-sdk*' -ErrorAction SilentlyContinue)
  foreach ($dir in $sdk) { $dirs += (Join-Path $dir.FullName 'lib') }
  foreach ($dir in $dirs) {
    if ($dir -and (Test-Path $dir)) {
      $jars = @(Get-ChildItem $dir -Filter 'javafx-*-win.jar' -ErrorAction SilentlyContinue)
      if ($jars.Count -ge 3) { return $dir }
    }
  }
  throw 'JavaFX jars not found. Pass -FxDir <dir containing javafx-*-win.jar>.'
}

$fx = Find-FxDir $FxDir
$font = Join-Path $root '..\..\app\src\main\resources\fonts\jetbrains-mono\JetBrainsMono-Regular.ttf'
if (-not (Test-Path $font)) { throw "Bundled font not found: $font" }

if (Test-Path $send) { Remove-Item $send -Recurse -Force }
New-Item -ItemType Directory -Force -Path (Join-Path $send 'cases'), (Join-Path $send 'fonts'), (Join-Path $send 'lib') | Out-Null

Copy-Item (Join-Path $root 'Repro.java') $send
Copy-Item (Join-Path $root 'ReproApp.java') $send
Copy-Item (Join-Path $root 'run-repro.ps1') $send
Copy-Item (Join-Path $root 'SEND-README.md') (Join-Path $send 'README.md')
Copy-Item (Join-Path $root 'cases\minimal-03AA-1C7B.txt') (Join-Path $send 'cases')
Copy-Item $font (Join-Path $send 'fonts')
foreach ($name in 'javafx-base', 'javafx-graphics', 'javafx-controls') {
  $jar = @(Get-ChildItem $fx -Filter "$name-*-win.jar" -ErrorAction SilentlyContinue)
  if ($jar.Count -eq 0) { throw "$name-*-win.jar not found in $fx" }
  Copy-Item $jar[0].FullName (Join-Path $send 'lib')
}

$zip = Join-Path $root 'javafx-glyphoffset-repro.zip'
if (-not $NoZip) {
  if (Test-Path $zip) { Remove-Item $zip -Force }
  Compress-Archive -Path (Join-Path $send '*') -DestinationPath $zip -CompressionLevel Optimal
  'zip      : {0} ({1:N1} MB)' -f $zip, ((Get-Item $zip).Length / 1MB)
}

$files = @(Get-ChildItem $send -Recurse -File)
'folder   : {0} ({1} files, {2:N1} MB)' -f $send, $files.Count, (($files | Measure-Object Length -Sum).Sum / 1MB)
foreach ($file in $files) { '  ' + $file.FullName.Substring($send.Length + 1) }
