<#
  FableCode 的 JavaFX 冒烟：编译并运行一个 EXTENDED 窗口，确认「窗口壳 + 组件 + 主题」跑得起来。
  源码放在 target/smoke 下，不入仓库（M1 遗留骨架，需自备 FxSmoke.java）。

  多模块（P1）后 classpath 要同时带 app 与 fableui 两个模块的 target\classes。

  用法： .\scripts\fx-smoke.ps1
#>
param([switch]$KeepOpen)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot '_jvm-quiet.ps1')
try { chcp 65001 | Out-Null; [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$RepoRoot = Split-Path -Parent $PSScriptRoot
$src = Join-Path $RepoRoot 'target\smoke\FxSmoke.java'
$out = Join-Path $RepoRoot 'target\smoke\classes'
$classes = @(
  (Join-Path $RepoRoot 'app\target\classes'),
  (Join-Path $RepoRoot 'fableui\target\classes')
)
$R = 'D:\apache-maven\repository'
$jfx = @(
  (Join-Path $R 'org\openjfx\javafx-base\27.0.1\javafx-base-27.0.1-win.jar'),
  (Join-Path $R 'org\openjfx\javafx-graphics\27.0.1\javafx-graphics-27.0.1-win.jar'),
  (Join-Path $R 'org\openjfx\javafx-controls\27.0.1\javafx-controls-27.0.1-win.jar')
)
foreach ($j in $jfx) { if (-not (Test-Path $j)) { throw "缺 $j" } }
New-Item -ItemType Directory -Force -Path $out | Out-Null
$mp = $jfx -join ';'
$cp = $classes -join ';'

Write-Host "编译冒烟…" -ForegroundColor DarkGray
# 注意：源文件里用 FxShell 等本工程类，classpath 必须带上 target\classes
& javac --module-path $mp --add-modules javafx.controls -cp $cp -d $out $src
if ($LASTEXITCODE -ne 0) { throw "编译失败" }

Write-Host "运行冒烟…" -ForegroundColor Cyan
$javaArgs = @(Get-FableQuietJvmOptions -NativeAccess 'ALL-UNNAMED,javafx.graphics') + @(
  '-Dfile.encoding=UTF-8',
  '-Dstdout.encoding=UTF-8',
  '--module-path', $mp,
  '--add-modules', 'javafx.controls',
  '-cp', "$out;$cp",
  'FxSmoke'
)
& java @javaArgs
Write-Host "退出码 $LASTEXITCODE"
