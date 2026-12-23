# SPDX-License-Identifier: GPL-3.0-only
# Builds the Windows installers (.msi and .exe) into desktop\build\compose\binaries\main.
# Needs JDK 25 or newer with jpackage, the version the project builds with: Android Studio's bundled one
# has no jpackage. Set JAVA_HOME to pick one.
# The first run downloads WiX Toolset 3.11 into build\, which jpackage writes the installers with.
function Test-Jdk($dir) {
    $dir -and (Test-Path "$dir\bin\jpackage.exe") -and
        ((Get-Content "$dir\release" -ErrorAction SilentlyContinue) -match '^JAVA_VERSION="(2[5-9]|[3-9]\d)\b')
}
if (-not (Test-Jdk $env:JAVA_HOME)) {
    $env:JAVA_HOME = Get-ChildItem -Directory -ErrorAction SilentlyContinue "$env:USERPROFILE\.jdks", "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium", "$env:ProgramFiles\Microsoft" |
        Where-Object { Test-Jdk $_.FullName } | Select-Object -Last 1 -ExpandProperty FullName
}
if (-not $env:JAVA_HOME) { throw "No JDK 25 or newer with jpackage found. Install one and set JAVA_HOME to it." }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
& "$PSScriptRoot\gradlew.bat" -p $PSScriptRoot :desktop:packageMsi :desktop:packageExe
if ($LASTEXITCODE -eq 0) { Get-ChildItem "$PSScriptRoot\desktop\build\compose\binaries\main\msi", "$PSScriptRoot\desktop\build\compose\binaries\main\exe" }
