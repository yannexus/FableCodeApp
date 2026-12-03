<#
  启动 FableCode。

  默认走 JavaFX 入口（com.fablecode.App → FxApp）；加 -Swing 走迁移期的旧 Swing 界面。

  依赖不硬编码：先用 mvn dependency:build-classpath 生成 app\target\cp.txt，再拼模块路径 ——
  硬编码版本号会随 pom 变化失效（第一次就这么踩的：jackson-annotations 版本对不上）。
  多模块（P1）后入口在 app 模块：编译只跑 -pl app -am，同级模块由 reactor 解析到
  fableui\target\classes，不需要先 install。

  用法：
    .\scripts\run-app.ps1
    .\scripts\run-app.ps1 -Swing
    .\scripts\run-app.ps1 -NoBuild
#>
param([switch]$Swing, [switch]$NoBuild)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot '_jvm-quiet.ps1')
Enable-FableQuietMaven
try { chcp 65001 | Out-Null; [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$RepoRoot = Split-Path -Parent $PSScriptRoot
$classes = Join-Path $RepoRoot 'app\target\classes'
$uiClasses = Join-Path $RepoRoot 'fableui\target\classes'
$cpFile = Join-Path $RepoRoot 'app\target\cp.txt'

if (-not $NoBuild) {
  Push-Location $RepoRoot
  try {
    $env:Path = "D:\apache-maven\bin;" + $env:Path
    & mvn -o -q -B -DskipTests -pl app -am compile
    if ($LASTEXITCODE -ne 0) { throw "编译失败" }
  } finally { Pop-Location }
}
if (-not (Test-Path $classes)) { throw "缺编译产物：$classes" }
if (-not (Test-Path $uiClasses)) { throw "缺编译产物：$uiClasses" }

# 生成/复用依赖清单（输出路径相对各模块 basedir，故落在 app\target 下）
Push-Location $RepoRoot
try {
  $env:Path = "D:\apache-maven\bin;" + $env:Path
  & mvn -o -q -B -pl app -am dependency:build-classpath "-Dmdep.outputFile=target\cp.txt" -DincludeScope=runtime
  if ($LASTEXITCODE -ne 0) { throw "生成 classpath 失败" }
} finally { Pop-Location }
if (-not (Test-Path $cpFile)) { throw "缺 $cpFile" }

$deps = (Get-Content $cpFile -Raw).Trim() -split ';' | Where-Object { $_ }
$jfxJars = $deps | Where-Object { $_ -like '*\org\openjfx\*' }
# dependency:build-classpath 会把未 install 的同级模块解析成本地仓库里的旧 jar；
# 开发期必须让 fableui 走 reactor 的 target\classes，否则组件签名一改就 NoSuchMethodError。
$otherJars = $deps | Where-Object {
  $_ -notlike '*\org\openjfx\*' -and $_ -notlike '*\fableui\*'
}

$modulePath = ($jfxJars -join ';')
$classPath = (@($classes, $uiClasses) + $otherJars) -join ';'
Write-Host ("模块 {0} 个 / classpath {1} 项" -f $jfxJars.Count, $otherJars.Count) -ForegroundColor DarkGray

# 模块化简写：JavaFX 的原生加载记在 javafx.graphics 名下，只授权 ALL-UNNAMED 盖不住它。
$javaArgs = @(Get-FableQuietJvmOptions -NativeAccess 'ALL-UNNAMED,javafx.graphics') + @(
  '-Dfile.encoding=UTF-8',
  '-Dstdout.encoding=UTF-8',
  '--module-path', $modulePath,
  '--add-modules', 'javafx.controls',
  '-cp', $classPath
)
if ($Swing) { $javaArgs += '-Dfablecode.ui=swing' }
$javaArgs += 'com.fablecode.App'

Write-Host ("启动 FableCode（{0}）…" -f $(if ($Swing) { 'Swing 旧界面' } else { 'JavaFX 新入口' })) -ForegroundColor Cyan
& java @javaArgs
Write-Host "退出码 $LASTEXITCODE"
