param([string]$Sdk="$env:LOCALAPPDATA\Android\Sdk",[string]$Jdk=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath $PSScriptRoot
$env:JAVA_HOME=$Jdk
$tools="$Sdk\build-tools\36.1.0"; $android="$Sdk\platforms\android-36\android.jar"
$env:Path="$Jdk\bin;$tools;$env:Path"
function Assert-Success {if ($LASTEXITCODE -ne 0){throw "Build command returned $LASTEXITCODE"}}
New-Item -ItemType Directory -Force bin,bin/classes,bin/dex,bin/gen | Out-Null
aapt2.exe compile --dir res -o bin/resources.zip;Assert-Success
aapt2.exe link -o bin/base.apk --manifest AndroidManifest.xml -I $android --java bin/gen --min-sdk-version 26 --target-sdk-version 36 bin/resources.zip;Assert-Success
$files=Get-ChildItem -Path app,core,bin/gen -Recurse -File -Filter '*.java'
javac.exe -encoding UTF-8 -source 8 -target 8 -bootclasspath "$android;$tools\core-lambda-stubs.jar" -d bin/classes $files.FullName;Assert-Success
jar.exe cf bin/input.jar -C bin/classes .;Assert-Success
d8.bat --release --lib $android --min-api 26 --output bin/dex bin/input.jar;Assert-Success
jar.exe uf bin/base.apk -C bin/dex classes.dex;Assert-Success
zipalign.exe -f 4 bin/base.apk bin/aligned.apk;Assert-Success
if(!(Test-Path -LiteralPath bin/local.jks)){
    $env:PILI_LOCAL_PASS=[guid]::NewGuid().ToString('N')
    keytool.exe -genkeypair -keystore bin/local.jks -alias piliskip -keyalg RSA -keysize 3072 -validity 8500 -dname "CN=PiliSkip Local Build" -storepass:env PILI_LOCAL_PASS -keypass:env PILI_LOCAL_PASS;Assert-Success
    $env:PILI_LOCAL_PASS | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -Encoding ascii bin/key.dpapi
}else{
    $secure=Get-Content bin/key.dpapi | ConvertTo-SecureString
    $env:PILI_LOCAL_PASS=([pscredential]::new('local',$secure)).GetNetworkCredential().Password
}
try {
    apksigner.bat sign --ks bin/local.jks --ks-pass env:PILI_LOCAL_PASS --key-pass env:PILI_LOCAL_PASS --ks-key-alias piliskip --out bin/PiliSkip.apk bin/aligned.apk;Assert-Success
}finally{Remove-Item Env:PILI_LOCAL_PASS -ErrorAction SilentlyContinue}
apksigner.bat verify --verbose --print-certs bin/PiliSkip.apk;Assert-Success
zipalign.exe -c 4 bin/PiliSkip.apk;Assert-Success
aapt.exe dump badging bin/PiliSkip.apk | Select-String 'package:|launchable-activity|sdkVersion|application-label|uses-permission'

