# 启动 FableCode 桌面主窗口（M2 开发期）。
# 用法：.\scripts\run-ui.ps1
# -Dfablecode.home 是可选参数：覆盖默认应用根目录 ~/.fablecode（user.home + .fablecode，优先级最高）。
# 这里指向 target\ui-home 只为脚本隔离；不带它时配置、日志、settings.json、sessions.json、
# acp/acp.json 都落在 ~/.fablecode。
$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot '_jvm-quiet.ps1')
Enable-FableQuietMaven
$projectRoot = Split-Path -Parent $PSScriptRoot
$uiClasses = Join-Path $projectRoot "fableui\target\classes"

Push-Location $projectRoot
try {
    mvn -q -DskipTests -pl app -am compile dependency:build-classpath "-Dmdep.outputFile=target\ui-classpath.txt" "-DincludeScope=runtime"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    # 未 install 的同级模块会解析成本地仓库里的旧 jar，开发期必须用 reactor 的 target\classes。
    $classpath = ((Get-Content "app\target\ui-classpath.txt" -Raw).Trim() -split ';' |
        Where-Object { $_ -and $_ -notlike '*\fableui\*' }) -join ';'
    # JDK 25 对 JNA 的原生访问默认告警；显式授权未命名模块，避免控制台噪声。
    $javaArgs = @(Get-FableQuietJvmOptions) + @(
        "-Dfablecode.home=target\ui-home",
        "-cp", "app\target\classes;$uiClasses;$classpath",
        "com.fablecode.App"
    )
    & java @javaArgs
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
