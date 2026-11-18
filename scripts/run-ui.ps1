# 启动 FableCode 桌面主窗口（M2 开发期）。
# 用法：.\scripts\run-ui.ps1
# -Dfablecode.home 是可选参数：覆盖默认应用根目录 ~/.fablecode（user.home + .fablecode，优先级最高）。
# 这里指向 target\ui-home 只为脚本隔离；不带它时配置、日志、settings.json、sessions.json、
# acp/acp.json 都落在 ~/.fablecode。
$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot

Push-Location $projectRoot
try {
    mvn -q -DskipTests -pl app -am compile dependency:build-classpath "-Dmdep.outputFile=target\ui-classpath.txt" "-DincludeScope=runtime"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $classpath = (Get-Content "app\target\ui-classpath.txt" -Raw).Trim()
    # JDK 25 对 JNA 的原生访问默认告警；显式授权未命名模块，避免控制台噪声。
    & java "--enable-native-access=ALL-UNNAMED" "-Dfablecode.home=target\ui-home" -cp "app\target\classes;$classpath" com.fablecode.App
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
