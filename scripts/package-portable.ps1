<#
  打包 Windows 便携版（jlink 裁剪运行时 + jpackage app-image）。

  产物：dist\FableCode\FableCode.exe + runtime\ + app\
  - 运行时不依赖外部 JDK；启动时通过 -Dfablecode.home=$ROOTDIR 覆盖默认根目录 ~/.fablecode
    （user.home + .fablecode，优先级最高），因此 acp\ 与 data\ 都落在便携目录内；
    该覆盖只对便携映像生效，不带它时数据默认落在 ~/.fablecode。
  - jpackage 对非模块化应用（--input + --main-jar）默认塞入**整个 JDK 运行时**（约 137 MB）。
    这里先用 jlink 生成只含所需 JDK 模块的运行时，再通过 --runtime-image 交给 jpackage，
    便携包从约 135 MB 降到约 62 MB。JavaFX 仍走 classpath，不参与 jlink 模块裁剪。
  - 模块清单来自 jdeps（java.base/java.desktop/java.sql/jdk.jfr）+ 运行时必需项：
    java.logging（java.util.logging）、java.prefs（Preferences）、java.xml（XML 解析）、
    jdk.unsupported（sun.misc.Unsafe，Jackson/JavaFX 使用）。

  用法：
    .\scripts\package-portable.ps1
    .\scripts\package-portable.ps1 -Version 0.1.1 -Clean
    .\scripts\package-portable.ps1 -FullRuntime   # 排查模块缺失时退回完整运行时
#>
param(
  [string]$Version = '0.1.0',
  [string]$Name = 'FableCode',
  [switch]$Clean,
  [switch]$FullRuntime
)
$ErrorActionPreference = 'Stop'
try { chcp 65001 | Out-Null; [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$RepoRoot = Split-Path -Parent $PSScriptRoot
$Jdk = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\jpackage.exe'))) {
  $env:JAVA_HOME
} else {
  'D:\jdk-25'
}
$Jpackage = Join-Path $Jdk 'bin\jpackage.exe'
$Jlink = Join-Path $Jdk 'bin\jlink.exe'
$Jar = Join-Path $RepoRoot "app\target\fablecode-$Version.jar"
$InDir = Join-Path $RepoRoot 'target\package'
$RuntimeDir = Join-Path $RepoRoot 'target\runtime'
$Dist = Join-Path $RepoRoot 'dist'
$Modules = 'java.base,java.desktop,java.logging,java.prefs,java.sql,java.xml,jdk.jfr,jdk.unsupported'

if (-not (Test-Path $Jpackage)) { throw "找不到 jpackage：$Jpackage（设置 JAVA_HOME 或安装 JDK 25）" }
$JdkVersion = (& (Join-Path $Jdk 'bin\java.exe') -version 2>&1 | Select-Object -First 1)
if ($JdkVersion -notmatch '25') { throw "打包 JDK 必须是 25，当前：$JdkVersion" }

if ($Clean) {
  Remove-Item (Join-Path $RepoRoot 'target\package') -Recurse -Force -ErrorAction SilentlyContinue
  Remove-Item $RuntimeDir -Recurse -Force -ErrorAction SilentlyContinue
  # Windows 偶尔会短暂占用刚退出的映像文件；重试几次再判定失败，避免「目录已存在」。
  for ($attempt = 0; $attempt -lt 3 -and (Test-Path $Dist); $attempt++) {
    Remove-Item $Dist -Recurse -Force -ErrorAction SilentlyContinue
    if (Test-Path $Dist) { Start-Sleep -Milliseconds 700 }
  }
  if (Test-Path $Dist) { throw "无法清理旧的 dist 目录：$Dist（可能有进程占用）" }
}

Push-Location $RepoRoot
try {
  $env:Path = "D:\apache-maven\bin;" + $env:Path
  # 多模块（P1）：install 让 app 的 copy-dependencies 能从本地仓库解析 fableui /
  # fableui-theme 的 jar；只跑 package 的话同级模块只在 reactor 里，拷不出来。
  & mvn.cmd -o -q -B -DskipTests install
  if ($LASTEXITCODE -ne 0) { throw 'mvn install 失败' }

  & mvn.cmd -o -q -B -pl app dependency:copy-dependencies "-DoutputDirectory=$InDir" -DincludeScope=runtime
  if ($LASTEXITCODE -ne 0) { throw '复制运行时依赖失败' }
} finally { Pop-Location }

if (-not (Test-Path $Jar)) { throw "缺应用 jar：$Jar" }
Copy-Item $Jar $InDir -Force

# 1) jlink：只保留应用实际用到的 JDK 模块；JavaFX 仍由 classpath 提供。
$RuntimeImageArg = @()
if (-not $FullRuntime) {
  if (-not (Test-Path $Jlink)) { throw "找不到 jlink：$Jlink" }
  Remove-Item $RuntimeDir -Recurse -Force -ErrorAction SilentlyContinue
  & $Jlink `
    --add-modules $Modules `
    --strip-debug `
    --no-header-files `
    --no-man-pages `
    --compress=zip-6 `
    --output $RuntimeDir
  if ($LASTEXITCODE -ne 0) { throw "jlink 失败（退出码 $LASTEXITCODE）" }
  $RuntimeImageArg = @('--runtime-image', $RuntimeDir)
}

# 2) jpackage：$ROOTDIR 是映像根宏，不能在 PowerShell 里展开。
$homeOption = '-Dfablecode.home=$ROOTDIR'
& $Jpackage `
  --type app-image `
  --name $Name `
  --app-version $Version `
  --input $InDir `
  --main-jar (Split-Path $Jar -Leaf) `
  --main-class com.fablecode.App `
  --dest $Dist `
  @RuntimeImageArg `
  --java-options '-Dfile.encoding=UTF-8' `
  --java-options $homeOption `
  --java-options '--enable-native-access=ALL-UNNAMED'
if ($LASTEXITCODE -ne 0) { throw "jpackage 失败（退出码 $LASTEXITCODE）" }

$Out = Join-Path $Dist $Name
$RuntimeRelease = Join-Path $Out 'runtime\release'
$RuntimeLine = (Get-Content $RuntimeRelease | Select-Object -First 1)
if ($RuntimeLine -notmatch 'JAVA_VERSION="25') { throw "运行时不是 JDK 25：$RuntimeLine" }
$ModuleLine = (Get-Content $RuntimeRelease | Select-String '^MODULES=' | Select-Object -First 1)
$SizeMb = [math]::Round(((Get-ChildItem $Out -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
Write-Host "便携版已生成：$Out" -ForegroundColor Green
Write-Host "  运行时：$RuntimeLine"
Write-Host "  $ModuleLine"
Write-Host "  体积：$SizeMb MB"
Write-Host "  数据：acp\ 与 data\ 会在首次启动/保存时创建在映像根目录"
