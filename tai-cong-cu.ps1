# Tải 3 công cụ đóng gói APK vào thư mục tools và đối chiếu mã kiểm tra của nhà phát hành.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = 'Tls12'
$tools = Join-Path $PSScriptRoot 'tools'
$dl = Join-Path $tools 'tai-ve'
New-Item -ItemType Directory -Force $dl | Out-Null

function Get-Checked($url, $file, $algo, $hash) {
    $path = Join-Path $dl $file
    if (-not (Test-Path $path)) { Invoke-WebRequest $url -OutFile $path -UseBasicParsing }
    $got = (Get-FileHash $path -Algorithm $algo).Hash
    if ($got -ne $hash) { Remove-Item $path -Confirm:$false; throw "Sai ma kiem tra: $file" }
    "OK $algo $file ($([math]::Round((Get-Item $path).Length/1MB)) MB)" | Out-Host
    return $path
}
function Expand-To($zip, $name) {
    $dest = Join-Path $tools $name
    if (Test-Path $dest) { return }
    $tmp = Join-Path $tools "$name.tmp"
    if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force -Confirm:$false }
    Expand-Archive $zip $tmp
    $inner = @(Get-ChildItem $tmp)
    if ($inner.Count -ne 1) { throw "Goi $name co cau truc la" }
    Move-Item $inner[0].FullName $dest
    Remove-Item $tmp -Recurse -Force -Confirm:$false
}

$jdk = (Invoke-RestMethod 'https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse')[0].binary.package
Expand-To (Get-Checked $jdk.link $jdk.name 'SHA256' $jdk.checksum) 'jdk'

$base = 'https://dl.google.com/android/repository/'
$r = Invoke-WebRequest ($base + 'repository2-3.xml') -UseBasicParsing
[xml]$x = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
foreach ($p in @(@('build-tools;36.0.0', 'build-tools'), @('platforms;android-36', 'platform'))) {
    $pkg = @($x.DocumentElement.remotePackage | Where-Object { $_.path -eq $p[0] })[0]
    $a = @($pkg.archives.archive | Where-Object { -not $_.'host-os' -or $_.'host-os' -eq 'windows' })[0].complete
    $sum = if ($a.checksum.'#text') { $a.checksum.'#text' } else { $a.checksum }
    Expand-To (Get-Checked ($base + $a.url) $a.url 'SHA1' $sum) $p[1]
}
# Bộ nghe tiếng Việt: sherpa-onnx và model zipformer (đều giấy phép Apache 2.0), cùng thư viện Kotlin mà nó cần
$vk = Join-Path $tools 'sherpa'; New-Item -ItemType Directory -Force "$vk\model" | Out-Null
$gh = 'https://github.com/k2-fsa/sherpa-onnx/releases/download/'
Copy-Item (Get-Checked ($gh + 'v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar') 'sherpa-2.0.4.aar' 'SHA256' '0A8A733AEEC4DA28F0A22375606EE1C7D8B9C7125BABD707A9A0D4E3A3975087') "$vk\sherpa.aar"
$kt = 'https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.1.20/kotlin-stdlib-2.1.20.jar'
Copy-Item (Get-Checked $kt 'kotlin-stdlib-2.1.20.jar' 'SHA1' ([string](Invoke-RestMethod "$kt.sha1")).Trim().Substring(0, 40)) "$vk\kotlin.jar"
$mz = Get-Checked ($gh + 'asr-models/sherpa-onnx-zipformer-vi-int8-2025-04-20.tar.bz2') 'sherpa-onnx-zipformer-vi-int8-2025-04-20.tar.bz2' 'SHA256' '48D0FDC9B3515EB9B00C4DFEC2883207EE5EBE5C95B1959E7AFCE87FC3391938'
& "$env:SystemRoot\System32\tar.exe" -xjf $mz -C $dl; if ($LASTEXITCODE -ne 0) { throw 'Khong giai nen duoc bo nghe' }
foreach ($p in @(@('encoder-epoch-12-avg-8.int8.onnx', 'encoder.onnx'), @('decoder-epoch-12-avg-8.onnx', 'decoder.onnx'), @('joiner-epoch-12-avg-8.int8.onnx', 'joiner.onnx'), @('tokens.txt', 'tokens.txt'))) { Copy-Item "$dl\sherpa-onnx-zipformer-vi-int8-2025-04-20\$($p[0])" "$vk\model\$($p[1])" }
Get-ChildItem $tools | Select-Object -ExpandProperty Name
