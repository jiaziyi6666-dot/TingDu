# Sign with the Android SDK's apksig engine and check both JAR and modern APK readers.
param(
    [Parameter(Mandatory=$true)][string]$Keystore,
    [string]$Alias='listening',
    [string]$Output=''
)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{$env:ANDROID_SDK_ROOT}
$bt=Join-Path $sdk 'build-tools\35.0.0'
$jar=Join-Path $bt 'lib\apksigner.jar'
if(!$Output){$Output=Join-Path $PSScriptRoot 'stage/TingDu-Android.apk'}
$Keystore=(Resolve-Path -LiteralPath $Keystore).Path
$src=Join-Path $PSScriptRoot 'stage/unsigned.apk'
$tools=Join-Path $PSScriptRoot '../tools'
$localSecret=![bool]$env:TINGDU_SIGN_PASS
try {
    if($localSecret){$env:TINGDU_SIGN_PASS=Read-Host 'Signing keystore password' -MaskInput}
    & java.exe -Xmx720m -cp $jar (Join-Path $tools 'SignApk.java') $src $Output (Join-Path $bt 'zipalign.exe') $Keystore $Alias
} finally {
    if($localSecret){Remove-Item Env:TINGDU_SIGN_PASS -ErrorAction SilentlyContinue}
}
& python.exe -B (Join-Path $tools 'check_apk.py') $Output
