# 星布谷地帧率工坊 — no-Gradle build (Windows / PowerShell 7)
# JDK 25 + Android SDK build-tools 36.1.0 + platforms/android-35
$ErrorActionPreference = 'Continue'

$SDK = 'E:\Software\Android_Studio_SDK'
$BT = Join-Path $SDK 'build-tools\36.1.0'
$AJAR = Join-Path $SDK 'platforms\android-35\android.jar'
$JAVA_HOME = 'E:\Software\Android Studio\jbr'
$env:JAVA_HOME = $JAVA_HOME
$JAVAC = Join-Path $JAVA_HOME 'bin\javac.exe'
$KEYTOOL = Join-Path $JAVA_HOME 'bin\keytool.exe'
$SEVENZ = 'C:\Windows\system32\7z.exe'

$ROOT = $PSScriptRoot
$STAGE = 'E:\planetperf_build'
$BUILD = Join-Path $STAGE 'build'
$OUT = Join-Path $ROOT 'out'

Write-Host '== 0. copy to ASCII path =='
if (Test-Path $STAGE) { Remove-Item $STAGE -Recurse -Force }
New-Item -ItemType Directory -Force $STAGE | Out-Null
Copy-Item (Join-Path $ROOT 'src') $STAGE -Recurse
Copy-Item (Join-Path $ROOT 'stubs') $STAGE -Recurse
Copy-Item (Join-Path $ROOT 'res') $STAGE -Recurse
Copy-Item (Join-Path $ROOT 'assets') $STAGE -Recurse
Copy-Item (Join-Path $ROOT 'AndroidManifest.xml') $STAGE
New-Item -ItemType Directory -Force $BUILD, $OUT | Out-Null

Write-Host '== 1. compile Xposed stubs =='
$stubOut = Join-Path $BUILD 'stubs'
New-Item -ItemType Directory -Force $stubOut | Out-Null
$stubFiles = Get-ChildItem (Join-Path $STAGE 'stubs\de') -Recurse -Filter *.java | ForEach-Object FullName
& $JAVAC -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:-options -bootclasspath $AJAR -d $stubOut $stubFiles 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'stub compile failed' }

Write-Host '== 2. compile app =='
$classes = Join-Path $BUILD 'classes'
New-Item -ItemType Directory -Force $classes | Out-Null
$srcFiles = Get-ChildItem (Join-Path $STAGE 'src\io') -Recurse -Filter *.java | ForEach-Object FullName
& $JAVAC -encoding UTF-8 -source 8 -target 8 -nowarn -Xlint:-options -bootclasspath $AJAR -classpath $stubOut -d $classes $srcFiles 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'app compile failed' }

Write-Host '== 3. aapt2 =='
$resZip = Join-Path $BUILD 'res.zip'
& (Join-Path $BT 'aapt2.exe') compile --dir (Join-Path $STAGE 'res') -o $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }
$base = Join-Path $BUILD 'base.apk'
& (Join-Path $BT 'aapt2.exe') link -o $base -I $AJAR --manifest (Join-Path $STAGE 'AndroidManifest.xml') -A (Join-Path $STAGE 'assets') $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '== 4. d8 =='
$dex = Join-Path $BUILD 'dex'
New-Item -ItemType Directory -Force $dex | Out-Null
$classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object FullName
& (Join-Path $BT 'd8.bat') --release --min-api 26 --lib $AJAR --output $dex @classFiles 2>&1
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host '== 5. assemble =='
$unsigned = Join-Path $BUILD 'app.unsigned.apk'
Copy-Item $base $unsigned -Force
Push-Location $dex
& $SEVENZ a -tzip $unsigned 'classes.dex' | Out-Null
Pop-Location
$aligned = Join-Path $BUILD 'app.aligned.apk'
& (Join-Path $BT 'zipalign.exe') -f 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host '== 6. sign =='
$ks = Join-Path $ROOT 'planetperf.keystore'
if (-not (Test-Path $ks)) {
    & $KEYTOOL -genkeypair -keystore $ks -alias planetperf -keyalg RSA -keysize 2048 -validity 10000 `
        -storepass planetperf -keypass planetperf -dname "CN=Planet Perf, OU=Mod, O=Open, L=NA, S=NA, C=CN"
    if ($LASTEXITCODE -ne 0) { throw 'keystore generation failed' }
}
$final = Join-Path $OUT 'PlanetPerf-v2.2.apk'
& (Join-Path $BT 'apksigner.bat') sign --ks $ks --ks-pass pass:planetperf --key-pass pass:planetperf --out $final $aligned
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }
& (Join-Path $BT 'apksigner.bat') verify --print-certs $final

Write-Host ''
Write-Host '== done =='
Write-Host ("output: " + $final + "  (" + [math]::Round((Get-Item $final).Length / 1024.0, 1) + " KB)")
