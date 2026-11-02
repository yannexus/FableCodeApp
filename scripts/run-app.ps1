<#
  启动 FableCode。

  默认走 JavaFX 入口（com.fablecode.App → FxApp）；加 -Swing 走迁移期的旧 Swing 界面。

  依赖不硬编码：先用 mvn dependency:build-classpath 生成 target\cp.txt，再拼模块路径 ——
  硬编码版本号会随 pom 变化失效（第一次就这么踩的：jackson-annotations 版本对不上）。

  用法：
    .\scripts\run-app.ps1
    .\scripts\run-app.ps1 -Swing
    .\scripts\run-app.ps1 -NoBuild
#>
param([switch]$Swing, [switch]$NoBuild)
$ErrorActionPreference = 'Stop'
try { chcp 65001 | Out-Null; [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$RepoRoot = Split-Path -Parent $PSScriptRoot
$classes = Join-Path $RepoRoot 'target\classes'
$cpFile = Join-Path $RepoRoot 'target\cp.txt'

if (-not $NoBuild) {
  Push-Location $RepoRoot
  try {
    $env:Path = "D:\apache-maven\bin;" + $env:Path
    & mvn -o -q -B -DskipTests compile
    if ($LASTEXITCODE -ne 0) { throw "编译失败" }
  } finally { Pop-Location }
}
if (-not (Test-Path $classes)) { throw "缺编译产物：$classes" }

# 生成/复用依赖清单
Push-Location $RepoRoot
try {
  $env:Path = "D:\apache-maven\bin;" + $env:Path
  & mvn -o -q -B dependency:build-classpath "-Dmdep.outputFile=$cpFile" -DincludeScope=runtime
  if ($LASTEXITCODE -ne 0) { throw "生成 classpath 失败" }
} finally { Pop-Location }
if (-not (Test-Path $cpFile)) { throw "缺 $cpFile" }

$deps = (Get-Content $cpFile -Raw).Trim() -split ';' | Where-Object { $_ }
$jfxJars = $deps | Where-Object { $_ -like '*\org\openjfx\*' }
$otherJars = $deps | Where-Object { $_ -notlike '*\org\openjfx\*' }

$modulePath = ($jfxJars -join ';')
$classPath = (@($classes) + $otherJars) -join ';'
Write-Host ("模块 {0} 个 / classpath {1} 项" -f $jfxJars.Count, $otherJars.Count) -ForegroundColor DarkGray

$javaArgs = @(
  '-Dfile.encoding=UTF-8',
  '-Dstdout.encoding=UTF-8',
  '--enable-native-access=javafx.graphics',
  '--module-path', $modulePath,
  '--add-modules', 'javafx.controls',
  '-cp', $classPath
)
if ($Swing) { $javaArgs += '-Dfablecode.ui=swing' }
$javaArgs += 'com.fablecode.App'

Write-Host ("启动 FableCode（{0}）…" -f $(if ($Swing) { 'Swing 旧界面' } else { 'JavaFX 新入口' })) -ForegroundColor Cyan
& java @javaArgs
Write-Host "退出码 $LASTEXITCODE"
