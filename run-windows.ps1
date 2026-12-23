# SPDX-License-Identifier: GPL-3.0-only
# Starts the Windows app with the JDK and Android SDK that Android Studio installed.
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr" }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
& "$PSScriptRoot\gradlew.bat" -p $PSScriptRoot :desktop:run
