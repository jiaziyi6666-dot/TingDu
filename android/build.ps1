# PowerShell 7. Run tools/prepare.py --android before this script.
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }
if (!$sdk) {throw 'Set ANDROID_HOME to the Android SDK directory.'}
$bt = Join-Path $sdk 'build-tools\35.0.0'
$android = Join-Path $sdk 'platforms\android-35\android.jar'
function Confirm-BuildResult([string]$name) {
    if ($LASTEXITCODE -ne 0) { throw "Failed at $name" }
}
Push-Location $PSScriptRoot
try {
    foreach ($p in @('stage','export','classes')) {
        New-Item -ItemType Directory -Path $p -Force | Out-Null
    }
    $classes = Join-Path 'classes' ([guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $classes | Out-Null
    & "$bt\aapt2.exe" compile --dir res -o res.zip
    Confirm-BuildResult 'compile resources'
    & "$bt\aapt2.exe" link -o base.apk -I $android --manifest AndroidManifest.xml res.zip
    Confirm-BuildResult 'link resources'
    $sources = Get-ChildItem -LiteralPath src -Filter '*.java' | Select-Object -ExpandProperty FullName
    & javac.exe -encoding UTF-8 --release 11 -classpath "$android;libs/ort/classes.jar" -d $classes $sources
    Confirm-BuildResult 'javac'
    & jar.exe cf export/app.jar -C $classes .
    Confirm-BuildResult 'jar'
    & java.exe -Xmx768m -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib $android --output export export/app.jar libs/ort/classes.jar
    Confirm-BuildResult 'D8'
    & python.exe -B bundle.py
    Confirm-BuildResult 'assets'
    & "$bt\zipalign.exe" -f -P 16 4 stage/unsigned.apk stage/aligned.apk
    Confirm-BuildResult 'alignment'
    Write-Output 'Unsigned APK ready. Use android/sign.ps1 for stream-compatible signatures with your development key.'
} finally {
    Pop-Location
}
