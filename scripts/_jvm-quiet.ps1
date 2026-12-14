# 统一抑制 JDK 24+ 的两类启动告警，供 scripts/ 下的运行脚本共用。
#
#   WARNING: A restricted method in java.lang.System has been called
#            （jansi 的 System::load）→ --enable-native-access=ALL-UNNAMED
#   WARNING: A terminally deprecated method in sun.misc.Unsafe has been called
#            （guava 的 objectFieldOffset）→ --sun-misc-unsafe-memory-access=allow
#
# 这两条都来自 Maven 自己的 JVM（jansi / guava 在 Maven 的 lib 下），
# 所以关键是给 mvn 设置 MAVEN_OPTS；应用自身的 java 启动同样加上，覆盖 JavaFX / AWT 的原生加载。
#
# 只在 JDK 版本支持时追加：老 JDK 上多传未知参数会直接起不来。

$script:FableJvmMajor = $null

<#
.SYNOPSIS
当前 java 的主版本号（缓存；无法识别时返回 0）。
#>
function Get-FableJvmMajor {
    if ($null -ne $script:FableJvmMajor) {
        return $script:FableJvmMajor
    }
    $major = 0
    # java -version 把版本写到 stderr：调用方通常把 ErrorActionPreference 设成 Stop，
    # 那样这里会抛 NativeCommandError 被 catch 掉，结果永远拿不到版本号（静默失效）。
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $first = (& java -version 2>&1 | Select-Object -First 1) -join ''
        if ($first -match '"(\d+)') {
            $major = [int]$Matches[1]
        }
    } catch {
        # 没有 java 时返回 0：调用方拿到空参数，行为与改动前一致。
    } finally {
        $ErrorActionPreference = $previous
    }
    $script:FableJvmMajor = $major
    return $major
}

<#
.SYNOPSIS
按当前 JDK 能力返回应当追加的 JVM 参数（字符串数组，可为空）。

.PARAMETER NativeAccess
--enable-native-access 的模块列表。默认 ALL-UNNAMED（classpath 模式）；
用 --module-path 启动 JavaFX 的脚本要显式写 'ALL-UNNAMED,javafx.graphics'，
否则 JavaFX 自己的原生加载仍会告警——但也不能对非模块化 JVM 写 javafx.graphics，
JDK 会反过来说「Unknown module」。
#>
function Get-FableQuietJvmOptions {
    param([string]$NativeAccess = 'ALL-UNNAMED')
    $major = Get-FableJvmMajor
    $options = @()
    # --enable-native-access 自 JDK 17 起可用；ALL-UNNAMED 覆盖 jansi 这类未命名模块。
    if ($major -ge 17 -and -not [string]::IsNullOrWhiteSpace($NativeAccess)) {
        $options += "--enable-native-access=$NativeAccess"
    }
    # --sun-misc-unsafe-memory-access 自 JDK 24 起可用。
    if ($major -ge 24) {
        $options += '--sun-misc-unsafe-memory-access=allow'
    }
    return $options
}

<#
.SYNOPSIS
给当前进程设置 MAVEN_OPTS，让后续 mvn 调用不再打印上述告警。

.DESCRIPTION
不覆盖用户已有的 MAVEN_OPTS：已有相同参数时原样保留，否则追加在末尾。
#>
function Enable-FableQuietMaven {
    $options = @(Get-FableQuietJvmOptions)
    if ($options.Count -eq 0) {
        return
    }
    $existing = $env:MAVEN_OPTS
    $missing = @()
    foreach ($option in $options) {
        $flag = ($option -split '=')[0]
        if ([string]::IsNullOrWhiteSpace($existing) -or $existing -notmatch [regex]::Escape($flag)) {
            $missing += $option
        }
    }
    if ($missing.Count -eq 0) {
        return
    }
    $appended = $missing -join ' '
    if ([string]::IsNullOrWhiteSpace($existing)) {
        $env:MAVEN_OPTS = $appended
    } else {
        $env:MAVEN_OPTS = "$existing $appended"
    }
}