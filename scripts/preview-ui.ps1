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
