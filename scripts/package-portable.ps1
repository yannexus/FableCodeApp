<#
  打包 Windows 便携版（jlink 裁剪运行时 + jpackage app-image）。

  产物：dist\FableCode\FableCode.exe + runtime\ + app\
  - 运行时不依赖外部 JDK。默认不覆盖应用根目录：exe 与开发运行、CLI 一样读取
    ~/.fablecode（user.home + .fablecode）。只有显式加 -ImageLocalData 打包时，才通过
    -Dfablecode.home=$ROOTDIR 把 acp\ 与 data\ 固定在便携映像目录内。
  - AOT 缓存（JDK 25 Project Leyden）：暂不需要，脚本中的 AOT 段已整段注释保留备查；
    当前打包不生成 app\FableCode.aot，也不往 FableCode.cfg 写 -XX:AOTCache。
    需要恢复时去掉脚本里 AOT 段首尾的块注释标记即可。
  - JVM 堆固定 -Xms128m / -Xmx768m（经 jpackage --java-options 注入，写进 FableCode.cfg）。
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
    .\scripts\package-portable.ps1 -NoAot        # 兼容旧调用；AOT 已整段注释，此开关当前无效果
    .\scripts\package-portable.ps1 -ImageLocalData  # 显式把数据放在映像目录（真正的便携数据）

   注：每次运行都会先删除旧 dist 并打印各阶段进度；-Clean 额外清理 target 下的中间产物。
#>
param(
  [string]$Version = '0.1.0',
  [string]$Name = 'FableCode',
  [switch]$Clean,
  [switch]$FullRuntime,
  [switch]$NoAot,
  [switch]$ImageLocalData
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot '_jvm-quiet.ps1')
Enable-FableQuietMaven
function Show-PackStep { param([string]$Message) Write-Host "[打包] $Message" -ForegroundColor Cyan }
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
$AppIcon = Join-Path $RepoRoot 'app\src\main\resources\com\fablecode\ui\brand\fablecode.ico'
$InDir = Join-Path $RepoRoot 'target\package'
$RuntimeDir = Join-Path $RepoRoot 'target\runtime'
$Dist = Join-Path $RepoRoot 'dist'
$Modules = 'java.base,java.desktop,java.logging,java.prefs,java.sql,java.xml,jdk.jfr,jdk.unsupported'

if (-not (Test-Path $Jpackage)) { throw "找不到 jpackage：$Jpackage（设置 JAVA_HOME 或安装 JDK 25）" }
$JdkVersion = (& (Join-Path $Jdk 'bin\java.exe') -version 2>&1 | Select-Object -First 1)
if ($JdkVersion -notmatch '25') { throw "打包 JDK 必须是 25，当前：$JdkVersion" }

# 打包前先结束正在运行的 FableCode.exe：否则旧进程占用 dist / 运行时文件，清理旧目录会失败。
Show-PackStep "结束正在运行的 $Name.exe 进程"
$running = Get-Process -Name $Name -ErrorAction SilentlyContinue
if ($running) {
  $running | Stop-Process -Force -ErrorAction SilentlyContinue
  $deadline = (Get-Date).AddSeconds(5)
  while ((Get-Process -Name $Name -ErrorAction SilentlyContinue) -and ((Get-Date) -lt $deadline)) {
    Start-Sleep -Milliseconds 200
  }
  if (Get-Process -Name $Name -ErrorAction SilentlyContinue) {
    throw "无法结束正在运行的 $Name.exe 进程，请手动退出后重试"
  }
}

# 每次打包前都删除旧 dist：app-image 不能覆盖已存在目录，残留文件也会污染本轮产物。
Show-PackStep '清理旧 dist 目录'
for ($attempt = 0; $attempt -lt 3 -and (Test-Path $Dist); $attempt++) {
  Remove-Item $Dist -Recurse -Force -ErrorAction SilentlyContinue
  if (Test-Path $Dist) { Start-Sleep -Milliseconds 700 }
}
if (Test-Path $Dist) { throw "无法清理旧的 dist 目录：$Dist（可能有进程占用）" }
if ($Clean) {
  Show-PackStep '清理中间产物（target\package、target\runtime）'
  Remove-Item (Join-Path $RepoRoot 'target\package') -Recurse -Force -ErrorAction SilentlyContinue
  Remove-Item $RuntimeDir -Recurse -Force -ErrorAction SilentlyContinue
}

Push-Location $RepoRoot
try {
  Show-PackStep '编译并安装模块（mvn install，-DskipTests）'
  $env:Path = "D:\apache-maven\bin;" + $env:Path
  # 多模块（P1）：install 让 app 的 copy-dependencies 能从本地仓库解析 fableui 的 jar；
  # 只跑 package 的话同级模块只在 reactor 里，拷不出来。
  & mvn.cmd -o -q -B -DskipTests install
  if ($LASTEXITCODE -ne 0) { throw 'mvn install 失败' }

  Show-PackStep '复制运行时依赖'
  & mvn.cmd -o -q -B -pl app dependency:copy-dependencies "-DoutputDirectory=$InDir" -DincludeScope=runtime
  if ($LASTEXITCODE -ne 0) { throw '复制运行时依赖失败' }
} finally { Pop-Location }

if (-not (Test-Path $Jar)) { throw "缺应用 jar：$Jar" }
if (-not (Test-Path $AppIcon)) { throw "缺应用图标：$AppIcon" }
Copy-Item $Jar $InDir -Force

# 1) jlink：只保留应用实际用到的 JDK 模块；JavaFX 仍由 classpath 提供。
$RuntimeImageArg = @()
if ($FullRuntime) { Show-PackStep '使用完整 JDK 运行时（-FullRuntime）' }
if (-not $FullRuntime) {
  if (-not (Test-Path $Jlink)) { throw "找不到 jlink：$Jlink" }
  Show-PackStep 'jlink 裁剪 JDK 运行时'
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

# 2) jpackage：默认不注入 fablecode.home，exe 从 ~/.fablecode 读取配置与数据。
#    -ImageLocalData 才注入 $ROOTDIR（jpackage 映像根宏，不能在 PowerShell 里展开）。
$JavaOptions = @(
  '--java-options', '-Dfile.encoding=UTF-8'
)
if ($ImageLocalData) {
  $JavaOptions += '--java-options', '-Dfablecode.home=$ROOTDIR'
}
$JavaOptions += '--java-options', '--enable-native-access=ALL-UNNAMED'
# 固定堆大小：小起步、可控上限，避免无界堆在长会话里吃掉过多内存。
$JavaOptions += '--java-options', '-Xms128m'
$JavaOptions += '--java-options', '-Xmx768m'
Show-PackStep 'jpackage 生成 app-image'
& $Jpackage `
  --type app-image `
  --name $Name `
  --app-version $Version `
  --input $InDir `
  --main-jar (Split-Path $Jar -Leaf) `
  --main-class com.fablecode.App `
  --icon $AppIcon `
  --dest $Dist `
  @RuntimeImageArg `
  @JavaOptions
if ($LASTEXITCODE -ne 0) { throw "jpackage 失败（退出码 $LASTEXITCODE）" }

$Out = Join-Path $Dist $Name
$RuntimeRelease = Join-Path $Out 'runtime\release'
$RuntimeLine = (Get-Content $RuntimeRelease | Select-Object -First 1)
if ($RuntimeLine -notmatch 'JAVA_VERSION="25') { throw "运行时不是 JDK 25：$RuntimeLine" }
$ModuleLine = (Get-Content $RuntimeRelease | Select-String '^MODULES=' | Select-Object -First 1)

# 3) AOT 缓存：暂不需要，整段注释保留备查（需要恢复时去掉下面的 <# ... #> 即可）。
<#
# 3) AOT 缓存：用离屏模式训练一次生产入口，退出时由 JVM 组装 FableCode.aot。
#    训练必须复用本轮 jpackage 生成的 runtime 与 classpath（缓存与二者强绑定，改 jar 就要重建）。
$AotMb = 0
if (-not $NoAot) {
  $AppDir = Join-Path $Out 'app'
  $Cfg = Join-Path $AppDir "$Name.cfg"
  $Cache = Join-Path $AppDir 'FableCode.aot'
  $RuntimeJava = Join-Path $Out 'runtime\bin\java.exe'
  if (-not (Test-Path $RuntimeJava)) { throw "找不到运行时 java：$RuntimeJava（无法生成 AOT 缓存）" }
  # classpath 必须从 jpackage 生成的 cfg 读取，保证训练与 exe 运行时完全一致
  $Cp = (Get-Content $Cfg | Where-Object { $_ -match '^app\.classpath=' } | ForEach-Object {
    $entry = ($_ -replace '^app\.classpath=', '') -replace '^\$APPDIR\\', ''
    Join-Path $AppDir $entry
  }) -join ';'
  if ([string]::IsNullOrWhiteSpace($Cp)) { throw '无法从 cfg 读取 app.classpath' }
  # shot 模式让训练跑离屏渲染后自动 Platform.exit()，不会打开真实窗口；输出到 target 目录。
  $ShotDir = Join-Path $RepoRoot 'target'
  if (-not (Test-Path $ShotDir)) { New-Item -ItemType Directory -Path $ShotDir | Out-Null }
  $Shot = Join-Path $ShotDir 'aot-training.png'
  Write-Host '生成 AOT 缓存（离屏训练一次，约 10 秒）…'
  & $RuntimeJava `
    '-XX:+UnlockExperimentalVMOptions' `
    "-XX:AOTCacheOutput=$Cache" `
    '-Dfile.encoding=UTF-8' `
    '--enable-native-access=ALL-UNNAMED' `
    "-Dfablecode.shot=$Shot" `
    -cp $Cp `
    com.fablecode.App 2>&1 | Out-Null
  if ($LASTEXITCODE -ne 0 -or -not (Test-Path $Cache) -or (Get-Item $Cache).Length -lt 1MB) {
    throw "AOT 缓存生成失败（退出码 $LASTEXITCODE）；可用 -NoAot 跳过"
  }
  # 把 AOT 选项写进 cfg：[JavaOptions] 段，$APPDIR 由 exe 启动时展开为 app 目录
  $lines = Get-Content $Cfg
  $idx = [Array]::IndexOf($lines, '[JavaOptions]')
  if ($idx -lt 0) { throw "cfg 缺少 [JavaOptions] 段：$Cfg" }
  $lines = $lines[0..$idx] + @(
    'java-options=-XX:+UnlockExperimentalVMOptions',
    "java-options=-XX:AOTCache=`$APPDIR\FableCode.aot"
  ) + $lines[($idx + 1)..($lines.Length - 1)]
  $lines | Set-Content $Cfg -Encoding UTF8
  # 验证：exe 离屏启动一次，确认日志真的报告 AOT-linked classes 已启用
  $env:JAVA_TOOL_OPTIONS = "-Dfablecode.shot=$Shot -Xlog:aot=info"
  $bootLog = & (Join-Path $Out "$Name.exe") 2>&1 | Out-String
  Remove-Item Env:JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue
  if ($bootLog -notmatch 'Using AOT-linked classes: true') {
    throw 'AOT 缓存未被 exe 加载（-Xlog:aot 未报告 AOT-linked classes）；可用 -NoAot 跳过'
  }
  $AotMb = [math]::Round((Get-Item $Cache).Length / 1MB, 1)
}
#>

$SizeMb = [math]::Round(((Get-ChildItem $Out -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
Write-Host "便携版已生成：$Out" -ForegroundColor Green
Write-Host "  运行时：$RuntimeLine"
Write-Host "  $ModuleLine"
Write-Host "  体积：$SizeMb MB"
Write-Host '  AOT 缓存：未启用（脚本中已注释，暂不需要）'
Write-Host $(if ($ImageLocalData) {
  "  数据：-ImageLocalData 已启用，acp\ 与 data\ 位于映像根目录"
} else {
  "  数据：默认 ~/.fablecode（acp\ 与 data\ 不在映像目录）"
})
