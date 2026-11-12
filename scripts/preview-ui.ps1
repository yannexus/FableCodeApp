# 启动带预览场景的 FableCode 主窗口（M2 UI 评审用）。
# 用法：.\scripts\preview-ui.ps1 -Scenario standard|long|running|empty|failed|settings-agents|settings-logging|settings-git|settings-about|settings-readonly|settings-dirty|settings-empty
# 说明：预览数据来自 src/main/java/com/fablecode/ui/fixture，只在开发期使用；
#       不带本脚本直接运行 run-ui.ps1 时窗口是真实的「无会话」状态。
param(
    [ValidateSet("standard", "long", "running", "empty", "failed", "settings-agents", "settings-logging", "settings-git",
     "settings-about", "settings-readonly", "settings-dirty", "settings-empty")]
    [string]$Scenario = "standard"
)
$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot

Push-Location $projectRoot
try {
    mvn -q -DskipTests compile dependency:build-classpath "-Dmdep.outputFile=target\ui-classpath.txt"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $classpath = Get-Content "target\ui-classpath.txt" -Raw
    # JDK 25 对 JNA 的原生访问默认告警；显式授权未命名模块，避免控制台噪声。
    & java "--enable-native-access=ALL-UNNAMED" "-Dfablecode.home=target\ui-home" "-Dfablecode.preview=$Scenario" -cp "target\classes;$classpath" com.fablecode.App
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
