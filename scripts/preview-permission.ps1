# 开发期预览权限审批对话框（模拟数据，不接入 ACP）。
# 用法：.\scripts\preview-permission.ps1
$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot

Push-Location $projectRoot
try {
    mvn -q -DskipTests test-compile dependency:build-classpath "-Dmdep.outputFile=target\preview-classpath.txt"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $classpath = Get-Content "target\preview-classpath.txt" -Raw
    & java "--enable-native-access=ALL-UNNAMED" "-Dfablecode.home=target\preview-home" `
        -cp "target\test-classes;target\classes;$classpath" com.fablecode.ui.PermissionDialogPreview
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
