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
Get-ChildItem $tools | Select-Object -ExpandProperty Name
