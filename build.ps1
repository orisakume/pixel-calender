$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Set-Location $PSScriptRoot
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Android\Android Studio\jbr' }
$bin = "$sdk\build-tools\36.0.0"
$jar = "$sdk\platforms\android-36\android.jar"
$out = Join-Path $PSScriptRoot 'build'
New-Item -Force -ItemType Directory "$out\generated","$out\classes" | Out-Null
& "$bin\aapt2.exe" compile --dir res -o "$out\resources.zip"
& "$bin\aapt2.exe" link -I $jar --manifest AndroidManifest.xml -A assets --java "$out\generated" -o "$out\base.apk" "$out\resources.zip"
$sources = @(Get-ChildItem src,"$out\generated" -Recurse -Filter *.java | ForEach-Object FullName)
& "$jdk\bin\javac.exe" -encoding UTF-8 --release 8 -cp $jar -d "$out\classes" @sources
& "$jdk\bin\jar.exe" cf "$out\classes.jar" -C "$out\classes" .
$env:JAVA_HOME = $jdk
& "$bin\d8.bat" --min-api 26 --lib $jar --output $out "$out\classes.jar"
Copy-Item "$out\base.apk" "$out\with-code.apk" -Force
Push-Location $out
try { & "$jdk\bin\jar.exe" uf with-code.apk classes.dex } finally { Pop-Location }
& "$bin\zipalign.exe" -f 4 "$out\with-code.apk" "$out\aligned.apk"
$key = "$out\debug.keystore"
if (!(Test-Path $key)) {
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $key -storepass android -keypass android -alias debug -keyalg RSA -validity 10000 -dname 'CN=Pixel Calender Debug'
}
& "$bin\apksigner.bat" sign --ks $key --ks-pass pass:android --out "$out\Pixel-Calender.apk" "$out\aligned.apk"
& "$bin\apksigner.bat" verify "$out\Pixel-Calender.apk"
