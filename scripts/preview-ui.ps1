# 离屏预览 FableCode UI 场景（唯一允许的预览方式，不显示窗口）。
# 用法：.\scripts\preview-ui.ps1 -Scenario standard
# -Dfablecode.home 是可选参数：覆盖默认应用根目录 ~/.fablecode（user.home + .fablecode，优先级最高）。
# 这里指向 target\ui-home 只为预览隔离；不带它时数据都落在 ~/.fablecode。
param(
    [string]$Scenario = "standard"
)

$validScenarios = @(
    "standard", "long", "running", "jump", "empty", "failed",
    "no-project", "no-sessions", "notes", "branch-error",
    "permission", "permission-custom", "permission-none", "perm-open", "perm-plan",
    "git", "git-clean", "git-norepo", "tabs", "drawer",
    "settings", "settings-agents", "settings-logging", "settings-git", "settings-about",
    "settings-readonly", "settings-dirty", "settings-invalid", "settings-empty",
    "settings-check-ok", "settings-check-fail"
)
if ($Scenario -notin $validScenarios) {
    throw "Unknown preview scenario: $Scenario"
}

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot

Push-Location $projectRoot
try {
    mvn -q -DskipTests compile dependency:build-classpath "-Dmdep.outputFile=target\ui-classpath.txt"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $classpath = Get-Content "target\ui-classpath.txt" -Raw
    & java "--enable-native-access=ALL-UNNAMED" "-Dfablecode.home=target\ui-home" "-Dfablecode.preview=$Scenario" -cp "target\classes;$classpath" com.fablecode.App
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
