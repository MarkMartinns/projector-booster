$ErrorActionPreference = "Stop"

$ProjectDir = $PSScriptRoot
$SdkDir = "C:\Users\mark\AppData\Local\Android\Sdk"
$BuildTools = "$SdkDir\build-tools\35.0.0"
$AndroidJar = "$SdkDir\platforms\android-34\android.jar"
$JavaHome = "C:\Program Files\Android\Android Studio\jbr"
$Keystore = "C:\Users\mark\.gemini\antigravity\scratch\tizentube-touch\tizentube-touch.jks"

$env:JAVA_HOME = $JavaHome
$env:PATH = "$JavaHome\bin;$env:PATH"

$BuildDir = Join-Path $ProjectDir "build"
$GenDir = Join-Path $BuildDir "gen"
$ClassesDir = Join-Path $BuildDir "classes"
$DexDir = Join-Path $BuildDir "dex"
$ResZip = Join-Path $BuildDir "res.zip"
$BaseApk = Join-Path $BuildDir "base.apk"
$UnsignedApk = Join-Path $BuildDir "unsigned.apk"
$AlignedApk = Join-Path $BuildDir "aligned.apk"
$FinalApk = Join-Path $ProjectDir "projector-boost.apk"

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path $GenDir, $ClassesDir, $DexDir | Out-Null

Write-Host "[1/6] Compiling resources with aapt2..."
& "$BuildTools\aapt2.exe" compile --dir (Join-Path $ProjectDir "res") -o $ResZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] Linking resources and generating R.java..."
& "$BuildTools\aapt2.exe" link `
    -I $AndroidJar `
    --manifest (Join-Path $ProjectDir "AndroidManifest.xml") `
    --java $GenDir `
    -o $BaseApk `
    $ResZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] Compiling Java sources..."
$JavaFiles = @(Get-ChildItem -Path (Join-Path $ProjectDir "src"), $GenDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
& "$JavaHome\bin\javac.exe" `
    --release 11 `
    -Xlint:all,-serial `
    -classpath $AndroidJar `
    -d $ClassesDir `
    @JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] Converting bytecode to DEX with d8..."
$ClassFiles = @(Get-ChildItem -Path $ClassesDir -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& "$BuildTools\d8.bat" `
    --min-api 26 `
    --lib $AndroidJar `
    --output $DexDir `
    @ClassFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/6] Packaging and aligning APK..."
Copy-Item $BaseApk $UnsignedApk -Force
Push-Location $DexDir
& "$JavaHome\bin\jar.exe" uf $UnsignedApk classes.dex
Pop-Location
if ($LASTEXITCODE -ne 0) { throw "jar packaging failed" }

& "$BuildTools\zipalign.exe" -f -p 4 $UnsignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "[6/6] Signing APK..."
& "$BuildTools\apksigner.bat" sign `
    --ks $Keystore `
    --ks-key-alias tizentube `
    --ks-pass pass:android `
    --key-pass pass:android `
    --out $FinalApk `
    $AlignedApk
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Host "Verifying signature..."
& "$BuildTools\apksigner.bat" verify --print-certs $FinalApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

Write-Host "Build succeeded: $FinalApk"
