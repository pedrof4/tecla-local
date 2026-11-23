[CmdletBinding()]
param([string]$Serial)

$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat assembleDebug
    if ($LASTEXITCODE -ne 0) {
        throw "assembleDebug falhou (codigo $LASTEXITCODE)."
    }

    $command = Get-Command adb -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    $adb = if ($command) { $command.Source } else { $null }
    if (-not $adb) {
        $defaultSdk = if ($env:LOCALAPPDATA) { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
        foreach ($sdk in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, $defaultSdk)) {
            if ($sdk) {
                $candidate = Join-Path $sdk 'platform-tools\adb.exe'
                if (Test-Path -LiteralPath $candidate -PathType Leaf) {
                    $adb = $candidate
                    break
                }
            }
        }
    }
    if (-not $adb) {
        throw 'adb indisponivel. Instale Android SDK Platform-Tools e defina ANDROID_HOME ou PATH.'
    }

    $apk = Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf)) {
        throw "APK ausente em $apk."
    }
    $adbArgs = @()
    if ($Serial) { $adbArgs += @('-s', $Serial) }
    $adbArgs += @('install', '-r', $apk)
    & $adb @adbArgs
    if ($LASTEXITCODE -ne 0) {
        throw "adb install falhou (codigo $LASTEXITCODE). Confira adb devices e a autorizacao do aparelho."
    }
} finally {
    Pop-Location
}
