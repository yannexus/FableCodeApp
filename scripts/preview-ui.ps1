# 离屏预览 FableCode UI 场景（唯一允许的预览方式，不显示窗口）。
# 用法：.\scripts\preview-ui.ps1 -Scenario standard
#       .\scripts\preview-ui.ps1 -Scenario git -Shot target\smoke\git.png [-Size 1280x820] [-Scale 1.25]
#       .\scripts\preview-ui.ps1 -Scenario standard -Shot target\smoke\h.png -Force ".f-tree-row-git-modified:hover"
# -Shot 走 -Dfablecode.shot 出 PNG 后退出；不带时只渲染场景（仍不显示窗口）。
# -Force 透传 -Dfablecode.shot.force：给匹配的节点强置伪类，用来拍 hover / selected / pressed 交互态。
# -Dfablecode.home 是可选参数：覆盖默认应用根目录 ~/.fablecode（user.home + .fablecode，优先级最高）。
# 这里指向 target\ui-home 只为预览隔离；不带它时数据都落在 ~/.fablecode。
param(
    [string]$Scenario = "standard",
    [string]$Shot = "",
    [string]$Size = "",
    [string]$Scale = "",
    [string]$Force = ""
)

$validScenarios = @(
    "standard", "long", "running", "jump", "empty", "failed", "composer-loading", "model-long-list",
    "mode-picker", "effort-picker", "image-preview", "composer-images", "composer-files", "composer-quote", "composer-drop",
    "composer-queue",
    "notices",
    "activity-thinking", "activity-waiting", "activity-responding",
    "no-project", "no-sessions", "notes", "branch-error",
    "permission", "permission-custom", "permission-none", "question", "mode-build", "mode-plan",
    "git", "git-clean", "git-norepo", "git-graph", "git-graph-detail", "tabs", "branch-compare", "drawer", "console",
    "settings", "settings-agents", "settings-logging", "settings-git", "settings-console", "settings-appearance", "settings-about",
    "settings-readonly", "settings-dirty", "settings-invalid", "settings-empty",
    "settings-check-ok", "settings-check-fail"
)
if ($Scenario -notin $validScenarios) {
    throw "Unknown preview scenario: $Scenario"
}

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot '_jvm-quiet.ps1')
Enable-FableQuietMaven
# mvn / java 都会往 stderr 写日志，Stop 语义下这会被当成终止错误（脚本直接退出、不出图）；
# 这里只按退出码判断成败。
$ErrorActionPreference = "Continue"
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
    if ($Shot) {
        # 出图目录不存在时 ImageIO 只会抛 FileNotFoundException，脚本先建好。
        $shotDir = Split-Path -Parent $Shot
        if ($shotDir) { New-Item -ItemType Directory -Force -Path $shotDir | Out-Null }
    }
    $javaArgs = @(Get-FableQuietJvmOptions) + @(
        "-Dfablecode.home=target\ui-home",
        "-Dfablecode.preview=$Scenario"
    )
    if ($Shot) {
        $javaArgs += "-Dfablecode.shot=$Shot"
        # 长列表 / 展开浮层的预览需要等一帧，再由 shot.wait 出图。
        if ($Scenario -in @("model-long-list", "mode-picker", "effort-picker", "image-preview", "notices", "jump", "branch-compare")) { $javaArgs += "-Dfablecode.shot.wait=400" }
    }
    if ($Size) { $javaArgs += "-Dfablecode.shot.size=$Size" }
    if ($Scale) { $javaArgs += "-Dfablecode.shot.scale=$Scale" }
    if ($Force) { $javaArgs += "-Dfablecode.shot.force=$Force" }
    $javaArgs += @("-cp", "app\target\classes;$uiClasses;$classpath", "com.fablecode.App")
    & java @javaArgs
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
