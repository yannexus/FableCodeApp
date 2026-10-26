# 启动 FableCode 桌面主窗口（M2 开发期）。
# 用法：.\scripts\run-ui.ps1
$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot

Push-Location $projectRoot
try {
    mvn -q -DskipTests compile dependency:build-classpath "-Dmdep.outputFile=target\ui-classpath.txt"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $classpath = Get-Content "target\ui-classpath.txt" -Raw
    & java "-Dfablecode.home=target\ui-home" -cp "target\classes;$classpath" com.fablecode.App
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
