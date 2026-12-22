<#
    BM Keyboard - round 3 (v7.15)

    Copies this drop's src/ over app\src and removes the old package folders.
    This is the same job the previous apply.ps1 did, so it can be used the same way.

    From the project root:
        powershell -ExecutionPolicy Bypass -File .\apply.ps1

    Or point it at the project from anywhere:
        powershell -ExecutionPolicy Bypass -File .\apply.ps1 -RepoRoot "D:\Projects\BMKeyboard"
#>
param(
    [string]$RepoRoot = (Split-Path -Parent $MyInvocation.MyCommand.Path)
)

$ErrorActionPreference = 'Stop'

$src = Join-Path $RepoRoot 'src'
$app = Join-Path $RepoRoot 'app'
$dst = Join-Path $app 'src'

if (-not (Test-Path $src)) {
    throw "There is no src folder next to apply.ps1 ($src). Unpack the drop into the project root first."
}
if (-not (Test-Path $dst)) {
    throw "There is no app\src under $RepoRoot. Put this drop in the project root, or pass -RepoRoot."
}

# 1. Merge the drop over app\src: changed files are overwritten, everything else is left alone.
Copy-Item -Path (Join-Path $src '*') -Destination $dst -Recurse -Force
Write-Host "Copied src over app\src."

# 2. Remove the old package folders, if any are still on disk.
$stale = @(
    (Join-Path $dst 'main\java\org\iosclone'),
    (Join-Path $dst 'debug\java\org\iosclone'),
    (Join-Path $dst 'test\java\org\iosclone'),
    (Join-Path $dst 'androidTest\java\org\iosclone')
)
foreach ($p in $stale) {
    if (Test-Path $p) {
        Remove-Item -Path $p -Recurse -Force
        Write-Host "Removed $p"
    }
}

# 3. Any org\ folder left empty by that goes too, so nothing stale ships in the APK.
Get-ChildItem -Path $dst -Recurse -Directory -Filter 'org' -ErrorAction SilentlyContinue | ForEach-Object {
    $left = Get-ChildItem -Path $_.FullName -Force
    if (-not $left) {
        Remove-Item -Path $_.FullName -Force
        Write-Host "Removed empty $($_.FullName)"
    }
}

Write-Host ""
Write-Host "Done. Two files in this drop are new:"
Write-Host "  app\src\main\java\com\bmcodz\keyboard\store\bmk_store_images.kt"
Write-Host "  app\src\main\java\com\bmcodz\keyboard\store\bmk_ios_progress.kt"
Write-Host "Both are in the com.bmcodz.keyboard.store package; no Gradle change is needed."
