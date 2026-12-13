# Splits a side-by-side picture of two card faces (MSE's export of a double-faced card) at the empty strip between them.
# Prints "split <gapStart> <gapEnd>" and writes <OutLeft> and <OutRight>, or prints "none" when the picture is a single card.
param([string]$Src, [string]$OutLeft, [string]$OutRight)
Add-Type -AssemblyName System.Drawing
$im = New-Object System.Drawing.Bitmap ([System.Drawing.Image]::FromFile($Src))
$w = $im.Width; $h = $im.Height
if ($w -lt $h * 1.2) { "none"; exit 0 }
$r = New-Object System.Drawing.Rectangle 0, 0, $w, $h
$d = $im.LockBits($r, [System.Drawing.Imaging.ImageLockMode]::ReadOnly, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$n = [Math]::Abs($d.Stride) * $h; $buf = New-Object byte[] $n
[System.Runtime.InteropServices.Marshal]::Copy($d.Scan0, $buf, 0, $n); $stride = $d.Stride
$im.UnlockBits($d)
# the background is the corner pixel; a gap column is background in every row
$b0 = $buf[0]; $b1 = $buf[1]; $b2 = $buf[2]; $b3 = $buf[3]
$gap = New-Object bool[] $w
for ($x = [int]($w * 0.3); $x -lt [int]($w * 0.7); $x++) {
  $ok = $true
  for ($y = 0; $y -lt $h; $y += 1) {
    $i = $y * $stride + $x * 4
    if ([Math]::Abs($buf[$i] - $b0) -gt 10 -or [Math]::Abs($buf[$i+1] - $b1) -gt 10 -or [Math]::Abs($buf[$i+2] - $b2) -gt 10 -or [Math]::Abs($buf[$i+3] - $b3) -gt 10) { $ok = $false; break }
  }
  $gap[$x] = $ok
}
$best = $null; $x = 0
while ($x -lt $w) {
  if ($gap[$x]) { $s = $x; while ($x -lt $w -and $gap[$x]) { $x++ }; $e = $x
    if ($null -eq $best -or [Math]::Abs((($s + $e) / 2) - $w / 2) -lt [Math]::Abs((($best[0] + $best[1]) / 2) - $w / 2)) { $best = @($s, $e) } }
  else { $x++ }
}
if ($null -eq $best) { "none"; exit 0 }
function Save-Part($x0, $x1, $out) {
  $pw = $x1 - $x0; $bmp = New-Object System.Drawing.Bitmap $pw, $h
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.DrawImage($im, (New-Object System.Drawing.Rectangle 0, 0, $pw, $h), $x0, 0, $pw, $h, 'Pixel')
  $g.Dispose(); $bmp.Save($out, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
}
Save-Part 0 $best[0] $OutLeft
Save-Part $best[1] $w $OutRight
"split $($best[0]) $($best[1])"
