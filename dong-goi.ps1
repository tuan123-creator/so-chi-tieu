# Đóng gói và ký APK. Mỗi lần sửa app: tăng $code và $name rồi chạy lại file này.
$ErrorActionPreference = 'Stop'
$code = 8; $name = '1.7'
$r = $PSScriptRoot; $app = "$r\app"; $out = "$r\build"; $key = "$r\khoa-ky"
$bt = "$r\tools\build-tools"; $jdk = "$r\tools\jdk"; $android = "$r\tools\platform\android.jar"
$env:JAVA_HOME = $jdk; $env:PATH = "$jdk\bin;$env:PATH"
function Test-Exit($what) { if ($LASTEXITCODE -ne 0) { throw "Loi o buoc: $what" } }

if (Test-Path $out) { Remove-Item $out -Recurse -Force -Confirm:$false }
New-Item -ItemType Directory -Force "$out\gen", "$out\cls", "$out\dex", "$out\voice", "$out\so", $key | Out-Null

# Bộ nghe tiếng Việt sherpa-onnx: model vào assets, thư viện máy vào lib
$vk = "$r\tools\sherpa"
if (-not (Test-Path "$vk\model\encoder.onnx")) { throw 'Thieu bo nghe, chay tai-cong-cu.ps1 truoc' }
# Để phẳng: aapt2 trên Windows ghi thư mục con bằng dấu \ và Android không đọc được
Get-ChildItem "$vk\model" -File | ForEach-Object { Copy-Item $_.FullName "$out\voice\ear-$($_.Name)" }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [IO.Compression.ZipFile]::OpenRead("$vk\sherpa.aar")
foreach ($e in $z.Entries) {
    $to = if ($e.FullName -eq 'classes.jar') { "$out\sherpa.jar" } elseif ($e.FullName -match '^jni/(arm64-v8a|armeabi-v7a)/([\w-]+\.so)$') { "$out\so\lib\$($Matches[1])\$($Matches[2])" } else { $null }
    if ($to) { New-Item -ItemType Directory -Force (Split-Path $to) | Out-Null; [IO.Compression.ZipFileExtensions]::ExtractToFile($e, $to, $true) }
}
$z.Dispose()

& "$bt\aapt2.exe" compile --dir "$app\res" -o "$out\res.zip"; Test-Exit 'aapt2 compile'
& "$bt\aapt2.exe" link -o "$out\base.apk" -I $android --manifest "$app\AndroidManifest.xml" -A "$app\assets" -A "$out\voice" --java "$out\gen" `
    --min-sdk-version 26 --target-sdk-version 34 --version-code $code --version-name $name "$out\res.zip"; Test-Exit 'aapt2 link'

$src = Get-ChildItem "$app\src", "$out\gen" -Recurse -Filter *.java | ForEach-Object FullName
& "$jdk\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -nowarn -bootclasspath $android -classpath "$bt\core-lambda-stubs.jar;$out\sherpa.jar;$vk\kotlin.jar" -d "$out\cls" $src; Test-Exit 'javac'
& "$jdk\bin\jar.exe" cf "$out\cls.jar" -C "$out\cls" .; Test-Exit 'jar'
& "$jdk\bin\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib $android --output "$out\dex" "$out\cls.jar" "$out\sherpa.jar" "$vk\kotlin.jar"; Test-Exit 'd8'
if (Test-Path "$out\dex\classes2.dex") { throw 'Nhieu hon mot file dex' }
& "$jdk\bin\jar.exe" uf "$out\base.apk" -C "$out\dex" classes.dex -C "$out\so" lib; Test-Exit 'them dex'
$z = [IO.Compression.ZipFile]::OpenRead("$out\base.apk"); $bad = @($z.Entries | Where-Object { $_.FullName.Contains('\') }).Count; $z.Dispose()
if ($bad) { throw 'Ten file trong APK co dau \, Android khong doc duoc' }
& "$bt\zipalign.exe" -f -p 4 "$out\base.apk" "$out\aligned.apk"; Test-Exit 'zipalign'

# Khóa ký: tạo đúng một lần. Mất khóa này thì không cập nhật đè lên app đã cài được.
$ks = "$key\dung-loser.jks"; $pwf = "$key\mat-khau.txt"
if (-not (Test-Path $ks)) {
    $b = New-Object byte[] 24; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
    [IO.File]::WriteAllText($pwf, [BitConverter]::ToString($b).Replace('-', ''))
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $ks -alias app -keyalg RSA -keysize 3072 -validity 18250 -dname 'CN=Dung Loser' -storepass:file $pwf -keypass:file $pwf; Test-Exit 'tao khoa'
}
$apk = "$r\Dung-Loser-$name.apk"
& "$jdk\bin\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $ks --ks-pass "file:$pwf" --v4-signing-enabled false --out $apk "$out\aligned.apk"; Test-Exit 'ky'
& "$jdk\bin\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $apk; Test-Exit 'kiem tra chu ky'
"Xong: $apk ($([math]::Round((Get-Item $apk).Length/1KB)) KB)"
