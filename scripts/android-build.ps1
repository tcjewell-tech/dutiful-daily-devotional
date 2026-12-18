<#
.SYNOPSIS
Builds and checks the Android app the way CI does (Windows PowerShell 5.1 or later).

.DESCRIPTION
With no arguments every step runs, in order. Name steps to run only those:

    powershell -ExecutionPolicy Bypass -File scripts\android-build.ps1
    powershell -ExecutionPolicy Bypass -File scripts\android-build.ps1 guard permissions

Steps:
    texts        devotional references match the bundled texts (skipped when Python is missing)
    guard        no networking code or web addresses in android\app\src\main
    build        unit tests, lint, debug and release APKs
    permissions  neither APK requests any permission

scripts/android-build.sh is the same script for macOS and Linux; keep the two in step.
#>
[CmdletBinding()]
param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [ValidateSet('texts', 'guard', 'build', 'permissions')]
    [string[]]$Step = @('texts', 'guard', 'build', 'permissions')
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Invoke-Texts {
    $python = Get-Command py, python3, python -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $python) {
        Write-Warning 'Python not found; skipping the text check.'
        return
    }
    & $python.Source -I (Join-Path $root 'scripts\check_texts.py')
    if ($LASTEXITCODE -ne 0) { throw 'The devotional references do not match the bundled texts.' }
}

function Invoke-Guard {
    $banned = 'java\.net|javax\.net|Https?URLConnection|okhttp|retrofit|ktor|volley|WebView|android\.webkit|Socket|DatagramChannel|DownloadManager|ConnectivityManager|HttpEngine|Cronet|androidx\.browser|CustomTabs|https?://'
    $source = Join-Path $root 'android\app\src\main'
    $hits = foreach ($file in Get-ChildItem $source -Recurse -File -Include *.kt, *.java, *.xml) {
        $number = 0
        foreach ($line in [IO.File]::ReadLines($file.FullName)) {
            $number++
            # XML has to declare Android schema namespaces; strip only exact xmlns attributes before searching.
            $checked = if ($file.Extension -eq '.xml') {
                $line -creplace 'xmlns:[A-Za-z0-9_-]+="http://schemas\.android\.com/(apk/res/android|apk/res-auto|tools|aapt)"', ''
            } else {
                $line
            }
            if ($checked -match $banned) {
                '{0}:{1}: {2}' -f $file.FullName.Substring($source.Length + 1), $number, $line.Trim()
            }
        }
    }
    if ($hits) {
        $hits | Write-Host
        throw 'Networking APIs or web addresses found in android\app\src\main (the app is offline by design).'
    }
    Write-Host 'No networking code in android\app\src\main.'
}

# Gradle needs Java 17 to 25: use JAVA_HOME if it fits, then Android Studio's bundled JDK, then java on PATH.
function Set-JavaHome {
    $candidates = @(
        $env:JAVA_HOME,
        (Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr')
    )
    $java = Get-Command java -ErrorAction SilentlyContinue
    if ($java) { $candidates += Split-Path -Parent (Split-Path -Parent $java.Source) }
    foreach ($candidate in $candidates) {
        if (-not $candidate) { continue }
        $release = Join-Path $candidate 'release'
        if (-not (Test-Path $release)) { continue }
        if ((Get-Content $release -Raw) -match 'JAVA_VERSION="(\d+)') {
            $major = [int]$Matches[1]
            if ($major -ge 17 -and $major -le 25) {
                $env:JAVA_HOME = $candidate
                Write-Host "Java ${major}: $candidate"
                return
            }
        }
    }
    throw 'No Java 17 to 25 found. Install Android Studio or set JAVA_HOME.'
}

function Set-AndroidHome {
    $candidates = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA 'Android\Sdk'))
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate 'build-tools'))) {
            $env:ANDROID_HOME = $candidate
            Write-Host "Android SDK: $candidate"
            return
        }
    }
    throw 'Android SDK not found. Install it with Android Studio or set ANDROID_HOME.'
}

function Invoke-Build {
    Set-JavaHome
    Set-AndroidHome
    Push-Location (Join-Path $root 'android')
    try {
        & .\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin lintDebug assembleDebug assembleRelease --no-daemon
        if ($LASTEXITCODE -ne 0) { throw 'The Gradle build failed.' }
    } finally {
        Pop-Location
    }
}

function Invoke-Permissions {
    Set-AndroidHome
    $buildToolsDir = Join-Path $env:ANDROID_HOME 'build-tools'
    $tools = Get-ChildItem $buildToolsDir -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^\d+(\.\d+)+' } |
        Sort-Object { [version]($_.Name -replace '[^0-9.].*$', '') } |
        Select-Object -Last 1
    if (-not $tools) { throw "No Android build-tools found in $buildToolsDir." }
    $aapt2 = Join-Path $tools.FullName 'aapt2.exe'
    if (-not (Test-Path $aapt2)) { throw "aapt2.exe not found at $aapt2." }
    $bad = $false
    foreach ($variant in 'debug', 'release') {
        $apks = @(Get-ChildItem (Join-Path $root "android\app\build\outputs\apk\$variant") -Filter *.apk -ErrorAction SilentlyContinue)
        if ($apks.Count -eq 0) { throw "No $variant APK. Run the build step first." }
        foreach ($apk in $apks) {
            $listed = & $aapt2 dump permissions $apk.FullName
            if ($LASTEXITCODE -ne 0) { throw "aapt2 could not read $($apk.Name)." }
            Write-Host $apk.Name
            $listed | ForEach-Object { Write-Host "    $_" }
            $pkgLine = $listed | Where-Object { $_ -match '^package:\s*([A-Za-z0-9_.]+)' } | Select-Object -First 1
            if (-not $pkgLine -or $pkgLine -notmatch '^package:\s*([A-Za-z0-9_.]+)') {
                throw "Could not parse package name from aapt2 output for $($apk.Name)."
            }
            $pkg = [regex]::Escape($Matches[1])
            # androidx adds one private permission scoped to this package (DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION);
            # it grants nothing. Any other uses-permission or uses-implied-permission fails.
            $allowed = "^uses-permission:\s*name='$pkg\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'$"
            if ($listed | Where-Object { $_ -match 'uses-(implied-)?permission' -and $_ -notmatch $allowed }) {
                $bad = $true
            }
        }
    }
    if ($bad) { throw 'An APK requests a permission. The app must request none.' }
    Write-Host 'Neither APK requests a permission.'
}

foreach ($name in $Step) {
    switch ($name) {
        'texts' { Invoke-Texts }
        'guard' { Invoke-Guard }
        'build' { Invoke-Build }
        'permissions' { Invoke-Permissions }
    }
}
