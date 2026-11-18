# 静态扫描 Java 源码中可能硬编码的用户可见文案。
# 仅检查常见 Swing/FableUI 文本入口；命中项需改用 I18nKeys + I18n.get(...)。
# 多模块（P1）后扫描 app 与 fableui 两个模块的源码根。
$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$sourceRoots = @(
    (Join-Path $projectRoot "app\src\main\java"),
    (Join-Path $projectRoot "fableui\src\main\java")
)
$patterns = @(
    'new\s+(?:JLabel|JButton|JFrame|JTextField|JTextArea|JToggleButton|JCheckBox|JRadioButton|FText)\s*\(\s*"([^"]*)"',
    '\.(?:setText|setToolTipText|appendHint|appendNotice)\s*\(\s*"([^"]*)"',
    'JOptionPane\.\w+\s*\([^;]*?"([^"]+)"'
)
$violations = @()
foreach ($sourceRoot in $sourceRoots) {
    Get-ChildItem $sourceRoot -Recurse -Filter *.java | ForEach-Object {
        $file = $_
        $lineNumber = 0
        Get-Content $file.FullName | ForEach-Object {
            $lineNumber++
            $text = $_
            $line = $text.Trim()
            if ($line.StartsWith("//") -or $line.StartsWith("*") -or $line.StartsWith("/*")) {
                return
            }
            foreach ($pattern in $patterns) {
                foreach ($match in [regex]::Matches($text, $pattern)) {
                    if ($match.Groups[1].Value.Length -gt 0) {
                        $violations += "{0}:{1}: {2}" -f $file.FullName, $lineNumber, $match.Value
                    }
                }
            }
        }
    }
}
if ($violations.Count -gt 0) {
    $violations | ForEach-Object { Write-Output $_ }
    Write-Error "Hardcoded user-visible text found. Use I18nKeys/I18n.get(...)."
    exit 1
}
Write-Output "i18n static scan passed."
