<#
  按窗口标题截图（自动枚举窗口，不用 FindWindow —— EXTENDED 窗口按标题查可能返回 0）。

  用途：界面改动的视觉验证。截图存到 target/smoke 下（不入仓库）。

  用法：
    .\scripts\shot-window.ps1 -Title "FableCode" -Out target\smoke\app.png
    .\scripts\shot-window.ps1 -Title "FableCode" -Out target\smoke\app.png -Full
#>
param(
  [Parameter(Mandatory = $true)][string]$Title,
  [Parameter(Mandatory = $true)][string]$Out,
  [switch]$Full
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Text;
using System.Runtime.InteropServices;
public static class W32Shot {
  [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
  public delegate bool EnumProc(IntPtr h, IntPtr p);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc cb, IntPtr p);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll", CharSet = CharSet.Unicode)] public static extern int GetWindowTextW(IntPtr h, StringBuilder s, int max);
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  public static IntPtr Find(string want) {
    IntPtr found = IntPtr.Zero;
    EnumWindows((h, p) => {
      if (!IsWindowVisible(h)) return true;
      var t = new StringBuilder(512); GetWindowTextW(h, t, 512);
      if (t.ToString() == want) { found = h; return false; }
      return true;
    }, IntPtr.Zero);
    return found;
  }
}
"@
[void][W32Shot]::SetProcessDPIAware()

$dir = Split-Path -Parent $Out
if ($dir) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }

if ($Full) {
  Add-Type -AssemblyName System.Windows.Forms
  $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $bmp = New-Object System.Drawing.Bitmap $b.Width, $b.Height
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.CopyFromScreen(0, 0, 0, 0, $bmp.Size)
  $g.Dispose()
  $bmp.Save((Join-Path (Resolve-Path $dir).Path (Split-Path -Leaf $Out)), [System.Drawing.Imaging.ImageFormat]::Png)
  $bmp.Dispose()
  Write-Host ("full {0} {1}x{2}" -f $Out, $b.Width, $b.Height)
  return
}

$h = [W32Shot]::Find($Title)
if ($h -eq [IntPtr]::Zero) { throw "找不到可见窗口：'$Title'" }
[void][W32Shot]::SetForegroundWindow($h)
Start-Sleep -Milliseconds 600
$r = New-Object W32Shot+RECT
[void][W32Shot]::GetWindowRect($h, [ref]$r)
$w = $r.Right - $r.Left; $hh = $r.Bottom - $r.Top
$bmp = New-Object System.Drawing.Bitmap $w, $hh
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.CopyFromScreen($r.Left, $r.Top, 0, 0, $bmp.Size)
$g.Dispose()
$bmp.Save((Join-Path (Resolve-Path $dir).Path (Split-Path -Leaf $Out)), [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()
Write-Host ("shot {0}  {1},{2} {3}x{4}" -f $Out, $r.Left, $r.Top, $w, $hh)
