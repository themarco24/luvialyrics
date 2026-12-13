$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, [Type]$t) { $task = $asTaskGeneric.MakeGenericMethod($t).Invoke($null, @($op)); $task.Wait(-1) | Out-Null; $task.Result }
[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
Add-Type -AssemblyName System.Drawing
[Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime] | Out-Null
$artKey = ''; $art = ''; $tries = 0
function Get-Art($thumb) {
  try {
    $ras = Await ($thumb.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    $stream = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($ras)
    $img = [System.Drawing.Image]::FromStream($stream)
    $bmp = New-Object System.Drawing.Bitmap 56, 56
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.DrawImage($img, 0, 0, 56, 56)
    $bytes = New-Object byte[] (56 * 56 * 3); $i = 0
    for ($y = 0; $y -lt 56; $y++) { for ($x = 0; $x -lt 56; $x++) {
      $c = $bmp.GetPixel($x, $y); $bytes[$i++] = $c.R; $bytes[$i++] = $c.G; $bytes[$i++] = $c.B } }
    $g.Dispose(); $bmp.Dispose(); $img.Dispose(); $stream.Dispose()
    return [Convert]::ToBase64String($bytes)
  } catch { return '' }
}
while ($true) {
  try {
    $s = $null
    foreach ($x in $mgr.GetSessions()) { if ($x.SourceAppUserModelId -like '*Spotify*') { $s = $x } }
    if (-not $s) { $s = $mgr.GetCurrentSession() }
    if ($s) {
      $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
      $t = $s.GetTimelineProperties()
      $st = $s.GetPlaybackInfo().PlaybackStatus
      $key = $p.Title + '|' + $p.Artist
      if ($key -ne $artKey) { $artKey = $key; $art = ''; $tries = 0 }
      # kapak bazen sarkidan sonra gelir: ilk saniyelerde yenile
      if ($tries -lt 4 -and $p.Thumbnail) { $new = Get-Art $p.Thumbnail; if ($new) { $art = $new }; $tries++ }
      $line = @($p.Title, $p.Artist, [math]::Round($t.Position.TotalSeconds, 2), [math]::Round($t.EndTime.TotalSeconds, 2), $st, $t.LastUpdatedTime.ToUnixTimeMilliseconds(), $s.SourceAppUserModelId, $art) -join "`t"
      [Console]::Out.WriteLine($line)
    } else { [Console]::Out.WriteLine('NONE') }
  } catch { [Console]::Out.WriteLine('NONE') }
  [Console]::Out.Flush()
  Start-Sleep -Milliseconds 1000
}
