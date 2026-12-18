$ErrorActionPreference = "Stop"
Push-Location -LiteralPath $PSScriptRoot
$oldJava = $env:JAVA_HOME
$oldSdk = $env:ANDROID_HOME
$oldGradle = $env:GRADLE_USER_HOME
try {
    $gradle = Join-Path $PSScriptRoot 'gradlew.bat'
    $localGradle = Join-Path $PSScriptRoot '.local\gradle-8.11.1\bin\gradle.bat'
    if (Test-Path -LiteralPath $localGradle) {
        $gradle = $localGradle
        $env:JAVA_HOME = Join-Path $PSScriptRoot '.local\jdk'
        $env:ANDROID_HOME = Join-Path $PSScriptRoot '.local\sdk'
        $env:GRADLE_USER_HOME = Join-Path $PSScriptRoot '.local\gradle-home'
    }
    & $gradle --console=plain testDebugUnitTest lintDebug assemblePreview
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed ($LASTEXITCODE)" }
    New-Item -ItemType Directory -Path dist -Force | Out-Null
    $output = 'dist\XtReal-0.3.0-arm64.apk'
    Copy-Item -LiteralPath 'app\build\outputs\apk\preview\app-preview.apk' -Destination $output
    Copy-Item -LiteralPath 'app\build\reports\home.png' -Destination 'dist\home.png'
    foreach ($name in 'settings', 'speech-modes', 'speech', 'trial-speech', 'voices', 'languages', 'speed', 'speakers',
            'home-en', 'speech-en', 'settings-en', 'reading-modes-en') {
        Copy-Item -LiteralPath "app\build\reports\$name.png" -Destination "dist\$name.png"
    }
    Get-FileHash -Algorithm SHA256 -LiteralPath $output | Format-List
} finally {
    $env:JAVA_HOME = $oldJava
    $env:ANDROID_HOME = $oldSdk
    $env:GRADLE_USER_HOME = $oldGradle
    Pop-Location
}
