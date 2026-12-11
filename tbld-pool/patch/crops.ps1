# Writes two enlarged crops of a card picture: <out>\title.png (title bar with the mana cost) and <out>\rules.png (type line and rules box),
# so the small mana, tap and energy symbols are read at a size where their colours are plain.
param([string]$Src, [string]$Out)
Add-Type -AssemblyName System.Drawing
$im = [System.Drawing.Image]::FromFile($Src)
New-Item -ItemType Directory -Force $Out | Out-Null
function Save-Crop($name, $y0, $y1) {
  $y = [int]($im.Height * $y0); $h = [int]($im.Height * ($y1 - $y0)); $w = $im.Width
  $sc = 1600.0 / $w
  $bmp = New-Object System.Drawing.Bitmap ([int]($w * $sc)), ([int]($h * $sc))
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.InterpolationMode = 'HighQualityBicubic'
  $g.DrawImage($im, (New-Object System.Drawing.Rectangle 0, 0, $bmp.Width, $bmp.Height), 0, $y, $w, $h, 'Pixel')
  $bmp.Save((Join-Path $Out "$name.png"), [System.Drawing.Imaging.ImageFormat]::Png)
  $g.Dispose(); $bmp.Dispose()
}
Save-Crop 'title' 0.02 0.13
Save-Crop 'rules' 0.55 0.97
$im.Dispose()
