# 运行 M1 命令行 ACP 原型。
# 用法：.\scripts\run-cli.ps1 -Prompt "Reply with PONG" [-WorkingDirectory <dir>] [-Agent <id>]
# -Dfablecode.home 是可选参数：覆盖默认应用根目录 ~/.fablecode（user.home + .fablecode，优先级最高）。
# 这里指向 target\cli-home 只为脚本隔离；不带它时配置与日志都落在 ~/.fablecode。
param(
    [string]$Prompt = "Reply with exactly the single word PONG. Do not use any tools.",
    [string]$WorkingDirectory = "",
    [string]$Agent = ""
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot '_jvm-quiet.ps1')
Enable-FableQuietMaven
$projectRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($WorkingDirectory)) {
    $WorkingDirectory = (Get-Location).Path
}

Push-Location $projectRoot
try {
    mvn -q -DskipTests -pl app -am compile dependency:build-classpath "-Dmdep.outputFile=target\cli-classpath.txt" "-DincludeScope=runtime"
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $classpath = (Get-Content "app\target\cli-classpath.txt" -Raw).Trim()
    $arguments = @(Get-FableQuietJvmOptions) + @(
        "-Dfablecode.home=target\cli-home",
        "-cp", "app\target\classes;$classpath",
        "com.fablecode.runtime.FableCodeCli",
        "--cwd", $WorkingDirectory,
        "--prompt", $Prompt
    )
    if (-not [string]::IsNullOrWhiteSpace($Agent)) {
        $arguments += "--agent"
        $arguments += $Agent
    }

    & java @arguments
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
