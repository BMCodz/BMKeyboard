$files = @(
    "app/src/main/java/org/iosclone/keyboard/settings/SettingsActivity.kt",
    "app/src/main/java/org/iosclone/keyboard/settings/ui/BMKSettingsScreen.kt",
    "app/src/main/java/org/iosclone/keyboard/store/BMKStoreScreen.kt",
    "app/src/main/java/org/iosclone/keyboard/store/BMKThemeDetailScreen.kt",
    "app/src/main/java/org/iosclone/keyboard/settings/ui/BMKSettingsV7Style.kt",
    "app/src/main/java/org/iosclone/keyboard/settings/ui/BMKSettingsV6Home.kt"
)
foreach ($f in $files) {
    $bytes = [System.IO.File]::ReadAllBytes((Resolve-Path $f).Path)
    $crlf = ($bytes | Where-Object { $_ -eq 13 }).Count
    $lf = ($bytes | Where-Object { $_ -eq 10 }).Count
    Write-Host ("{0}: CRLF={1} LF={2} total={3}" -f $f, $crlf, $lf, $bytes.Length)
}
