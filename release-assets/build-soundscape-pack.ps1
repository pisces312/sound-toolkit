# Builds soundscape-pack-v1.zip from awr1001/natures-music-android sources.
#
# Pipeline per asset:
#   download (pinned commit, cached) -> trim to <= 30 s -> loudness normalize
#   (loops: two-pass loudnorm to -21 LUFS; events: RMS to -21 dBFS with a
#   -1.5 dBFS peak clamp) -> fade (loops: 50 ms in + 150 ms out, matching
#   the bundled soundscape_* recipe; events: 150 ms fade-out only) -> 48 kHz
#   stereo OGG Vorbis q4.
#
# Also emits soundscape_index.json (catalog consumed by the player) and
# SOUNDSCAPE_LICENSES.md (CC BY 4.0 attribution + source mapping).
# Keep this script pure ASCII; Chinese names use \uXXXX and are unescaped at
# runtime so Windows PowerShell 5.1 never misreads a UTF-8 script as ANSI.
#
# Usage: ./build-soundscape-pack.ps1 [-SkipDownload]
# Requires ffmpeg and ffprobe on PATH.

param(
    [switch]$SkipDownload
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

$Commit = 'd67b19f3d84af53e438d5668b938196f0947a033'
$RawBase = "https://raw.githubusercontent.com/awr1001/natures-music-android/$Commit/app/src/main/res/raw"
$CacheDir = Join-Path $PSScriptRoot '.cache-soundscape'
$WorkDir = Join-Path $PSScriptRoot '.build-soundscape'
$OutZip = Join-Path $PSScriptRoot 'soundscape-pack-v1.zip'
$LicensesOut = Join-Path $PSScriptRoot 'SOUNDSCAPE_LICENSES.md'

# ---------------------------------------------------------------------------
# Asset plan. Loops and event groups map to upstream files in app/src/main/res/raw.
# NameZh uses \uXXXX escapes so this script stays pure ASCII.
# ---------------------------------------------------------------------------
$LoopPlan = @(
    @{ Id = 'river';      Src = 'river2.wav';  NameEn = 'Stream';          NameZh = '\u6eaa\u6d41' }
    @{ Id = 'heavy_rain'; Src = 'rain2.wav';   NameEn = 'Heavy Rain';      NameZh = '\u5927\u96e8' }
    @{ Id = 'downpour';   Src = 'rain3.wav';   NameEn = 'Downpour';        NameZh = '\u66b4\u96e8' }
    @{ Id = 'frogs';      Src = 'frogs.mp3';   NameEn = 'Frogs';           NameZh = '\u86d9\u9e23' }
    @{ Id = 'surf';       Src = 'owaves2.mp3'; NameEn = 'Ocean Surf';      NameZh = '\u6d8c\u6d6a' }
    @{ Id = 'soft_wind';  Src = 'swindb.wav';  NameEn = 'Soft Wind';       NameZh = '\u6e56\u7554\u5fae\u98ce' }
    @{ Id = 'city_night'; Src = 'city1.mp3';   NameEn = 'City Night';      NameZh = '\u57ce\u5e02\u591c' }
)

$EventPlan = @(
    @{ Id = 'thunder_far';   NameEn = 'Distant Thunder'; NameZh = '\u8fdc\u96f7';  IntervalSec = 15
       Src = @('dthunder1.mp3', 'dthunder2.mp3', 'dthunder3.mp3', 'dthunder4.mp3', 'dthunder5.mp3',
               'dthunder6.mp3', 'dthunder7.mp3', 'dthunder8.mp3', 'dthunder9.mp3') }
    @{ Id = 'thunder_close'; NameEn = 'Thunderstorm';    NameZh = '\u8fd1\u96f7';  IntervalSec = 22
       Src = @('ethunder1.mp3', 'ethunder2.mp3', 'ethunder3.mp3', 'ethunder4.mp3', 'ethunder5.mp3',
               'ethunder6.mp3', 'ethunder7.mp3', 'ethunder8.mp3', 'ethunder9.mp3') }
    @{ Id = 'birds';         NameEn = 'Birdsong';        NameZh = '\u9e1f\u9e23';  IntervalSec = 12
       Src = @('bird1.mp3', 'bird2.mp3', 'bird3.mp3', 'bird4l.mp3', 'bird5r.mp3', 'tweet1.mp3', 'tweet4.mp3') }
    @{ Id = 'loons';         NameEn = 'Loons';           NameZh = '\u6f5c\u9e1f';  IntervalSec = 25
       Src = @('loon1.mp3', 'loon2.mp3', 'loon3.mp3') }
    @{ Id = 'seagulls';      NameEn = 'Seagulls';        NameZh = '\u6d77\u9e25';  IntervalSec = 20
       Src = @('seagulls1.mp3', 'seagulls2.mp3', 'seagulls3.mp3', 'seagulls4.mp3', 'seagulls6.mp3', 'seagulls7.mp3') }
    @{ Id = 'train';         NameEn = 'Night Train';     NameZh = '\u591c\u884c\u706b\u8f66'; IntervalSec = 60
       Src = @('train1.mp3', 'train2.mp3', 'train3.mp3') }
    @{ Id = 'lake_waves';    NameEn = 'Lake Waves';      NameZh = '\u6e56\u6d6a';  IntervalSec = 8
       Src = @('waves1.mp3', 'waves2.mp3', 'waves4.mp3', 'waves6.mp3', 'waves7.mp3',
               'lwaves2.mp3', 'lwaves3.mp3', 'swaves4.mp3') }
)

$MaxSeconds = 30.0
$LoopFadeInSec = 0.05
$LoopFadeOutSec = 0.15
$EventFadeOutSec = 0.15

# ---------------------------------------------------------------------------
function Get-Duration([string]$Path) {
    $raw = & ffprobe -v error -show_entries format=duration -of default=noprint_wrappers=1:nokey=1 $Path
    return [double]::Parse($raw.Trim(), [Globalization.CultureInfo]::InvariantCulture)
}

function Get-LoudnormStats([string]$Path, [double]$Take) {
    # Function-scoped Continue prevents PS 5.1 from turning ffmpeg's stderr
    # (merged via 2>&1) into a terminating NativeCommandError.
    $ErrorActionPreference = 'Continue'
    $takeText = $Take.ToString('0.###', [Globalization.CultureInfo]::InvariantCulture)
    $out = & ffmpeg -hide_banner -nostats -i $Path -t $takeText `
        -af 'loudnorm=I=-21:TP=-3:LRA=11:print_format=json' -f null - 2>&1 | Out-String -Width 4096
    $m = [regex]::Match($out, '\{[^{}]*"input_i"[^{}]*\}')
    if (-not $m.Success) { throw "loudnorm stats not found for $Path" }
    return $m.Value | ConvertFrom-Json
}

function Get-VolumeStats([string]$Path) {
    $ErrorActionPreference = 'Continue'
    $out = & ffmpeg -hide_banner -nostats -i $Path -af volumedetect -f null - 2>&1 | Out-String -Width 4096
    $mean = [regex]::Match($out, 'mean_volume:\s*(-?[\d.]+) dB')
    $max = [regex]::Match($out, 'max_volume:\s*(-?[\d.]+) dB')
    if (-not $mean.Success -or -not $max.Success) { throw "volumedetect stats not found for $Path" }
    return @{
        Mean = [double]::Parse($mean.Groups[1].Value, [Globalization.CultureInfo]::InvariantCulture)
        Max = [double]::Parse($max.Groups[1].Value, [Globalization.CultureInfo]::InvariantCulture)
    }
}

function Convert-Loop([string]$Src, [string]$Dst) {
    $dur = Get-Duration $Src
    $take = [Math]::Min($dur, $MaxSeconds)
    $stats = Get-LoudnormStats $Src $take
    $fadeOutStart = ($take - $LoopFadeOutSec).ToString('0.###', [Globalization.CultureInfo]::InvariantCulture)
    $takeText = $take.ToString('0.###', [Globalization.CultureInfo]::InvariantCulture)
    $chain = "loudnorm=I=-21:TP=-3:LRA=11:measured_I=$($stats.input_i):measured_TP=$($stats.input_tp)" +
        ":measured_LRA=$($stats.input_lra):measured_thresh=$($stats.input_thresh)" +
        ":offset=$($stats.target_offset):linear=true" +
        ",aresample=48000" +
        ",afade=t=in:st=0:d=$LoopFadeInSec,afade=t=out:st=${fadeOutStart}:d=$LoopFadeOutSec"
    & ffmpeg -hide_banner -loglevel error -y -i $Src -t $takeText -af $chain -ac 2 -c:a libvorbis -q:a 4 $Dst
    if ($LASTEXITCODE -ne 0) { throw "ffmpeg failed for $Src" }
}

function Convert-Event([string]$Src, [string]$Dst) {
    $dur = Get-Duration $Src
    $take = [Math]::Min($dur, $MaxSeconds)
    $stats = Get-VolumeStats $Src
    $gain = -21.0 - $stats.Mean
    $headroom = -1.5 - $stats.Max
    if ($gain -gt $headroom) { $gain = $headroom }
    $gainText = $gain.ToString('0.00', [Globalization.CultureInfo]::InvariantCulture)
    $fadeOutStart = ($take - $EventFadeOutSec).ToString('0.###', [Globalization.CultureInfo]::InvariantCulture)
    $takeText = $take.ToString('0.###', [Globalization.CultureInfo]::InvariantCulture)
    $chain = "volume=${gainText}dB,aresample=48000,afade=t=out:st=${fadeOutStart}:d=$EventFadeOutSec"
    & ffmpeg -hide_banner -loglevel error -y -i $Src -t $takeText -af $chain -ac 2 -c:a libvorbis -q:a 4 $Dst
    if ($LASTEXITCODE -ne 0) { throw "ffmpeg failed for $Src" }
}

# ---------------------------------------------------------------------------
New-Item -ItemType Directory -Force $CacheDir, $WorkDir | Out-Null
if (Test-Path $OutZip) { Remove-Item $OutZip }

function Get-Source([string]$Name) {
    $path = Join-Path $CacheDir $Name
    if (-not (Test-Path $path) -or (Get-Item $path).Length -eq 0) {
        Write-Host "download $Name"
        if (Test-Path $path) { Remove-Item $path }
        & curl.exe -fL --retry 4 --retry-all-errors --connect-timeout 15 --speed-limit 1024 --speed-time 20 -sS -o $path "$RawBase/$Name"
        if ($LASTEXITCODE -ne 0) { throw "curl failed for $Name" }
    }
    return $path
}

$soundEntries = @()
$licenseRows = @()

foreach ($loop in $LoopPlan) {
    $src = Get-Source $loop.Src
    $rel = "loops/$($loop.Id).ogg"
    $dst = Join-Path $WorkDir $rel
    New-Item -ItemType Directory -Force (Split-Path $dst) | Out-Null
    Write-Host "loop    $($loop.Id) <- $($loop.Src)"
    Convert-Loop $src $dst
    $soundEntries += [ordered]@{
        id = $loop.Id; kind = 'loop'; nameEn = $loop.NameEn; nameZh = [regex]::Unescape($loop.NameZh)
        files = @($rel -replace '\\', '/')
    }
    $licenseRows += [ordered]@{ PackFile = $rel; UpstreamFile = $loop.Src; Track = $loop.NameEn }
}

foreach ($group in $EventPlan) {
    $files = @()
    $n = 0
    foreach ($srcName in $group.Src) {
        $n++
        $src = Get-Source $srcName
        $rel = "events/$($group.Id)/{0:d2}.ogg" -f $n
        $dst = Join-Path $WorkDir $rel
        New-Item -ItemType Directory -Force (Split-Path $dst) | Out-Null
        Write-Host "event   $($group.Id)/$('{0:d2}' -f $n) <- $srcName"
        Convert-Event $src $dst
        $files += ($rel -replace '\\', '/')
        $licenseRows += [ordered]@{ PackFile = $rel; UpstreamFile = $srcName; Track = $group.NameEn }
    }
    $soundEntries += [ordered]@{
        id = $group.Id; kind = 'event'; nameEn = $group.NameEn; nameZh = [regex]::Unescape($group.NameZh)
        files = $files
        event = [ordered]@{ intervalSec = $group.IntervalSec; jitter = 0.3; gainJitterDb = 3.0 }
    }
}

# ---------------------------------------------------------------------------
$index = [ordered]@{ packVersion = 1; sounds = $soundEntries }
$jsonText = ($index | ConvertTo-Json -Depth 6) -replace "`r`n", "`n"
[System.IO.File]::WriteAllText((Join-Path $WorkDir 'soundscape_index.json'), $jsonText, $Utf8NoBom)

$header = @"
# Soundscape pack attribution and licenses

> Generated: $(Get-Date -Format 'yyyy-MM-dd') (pinned upstream commit ``$Commit``)

Audio in this pack derives from
[awr1001/natures-music-android](https://github.com/awr1001/natures-music-android)
(source snapshot ``$Commit``). The upstream repository's ``LICENSE-ASSETS``
releases the audio under **CC BY 4.0** (Copyright (c) 2026 Aaron Roberts /
App-O-Matic): <https://creativecommons.org/licenses/by/4.0/>.

**Modification notice**: every file is a derived work - trimmed to at most
30 s, loudness-normalized to a -21 dBFS bed level (event clips keep their
relative character), faded (loops: 50 ms in / 150 ms out; event clips: 150 ms
out only), resampled to 48 kHz and re-encoded as OGG Vorbis. The seamless-loop
crossfade is applied by the player at runtime, not baked into the files.
Sound Toolkit source code is licensed separately under Apache-2.0.

| Pack file | Upstream file | Track |
|---|---|---|
"@

$lines = foreach ($row in $licenseRows) {
    "| ``$($row.PackFile)`` | ``$($row.UpstreamFile)`` | $($row.Track) |"
}
$licenseText = (($header, ($lines -join "`n"), '') -join "`n") -replace "`r`n", "`n"
[System.IO.File]::WriteAllText($LicensesOut, $licenseText, $Utf8NoBom)
Copy-Item $LicensesOut (Join-Path $WorkDir 'SOUNDSCAPE_LICENSES.md')

# ---------------------------------------------------------------------------
# Write entries explicitly with forward slashes. .NET Framework's
# ZipFile.CreateFromDirectory on Windows writes backslashes, which strict
# zip-slip guards on Android reject.
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zipStream = [System.IO.File]::Open($OutZip, [System.IO.FileMode]::CreateNew)
try {
    $archive = New-Object System.IO.Compression.ZipArchive($zipStream, [System.IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($file in Get-ChildItem $WorkDir -Recurse -File | Sort-Object FullName) {
            $entryName = $file.FullName.Substring($WorkDir.Length + 1) -replace '\\', '/'
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $archive, $file.FullName, $entryName,
                [System.IO.Compression.CompressionLevel]::NoCompression
            ) | Out-Null
        }
    } finally {
        $archive.Dispose()
    }
} finally {
    $zipStream.Dispose()
}

$hash = (Get-FileHash $OutZip -Algorithm SHA256).Hash.ToLowerInvariant()
$bytes = (Get-Item $OutZip).Length
Write-Host ""
Write-Host "built $OutZip"
Write-Host "bytes  = $bytes"
Write-Host "sha256 = $hash"
Write-Host "licenses -> $LicensesOut"
