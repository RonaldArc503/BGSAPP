$ErrorActionPreference = 'Stop'
$project = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$catalog = Get-Content (Join-Path $project 'art\hair\reference-catalog.json') -Raw | ConvertFrom-Json
$output = Join-Path $project 'feature\facefilter\src\main\assets\haircuts'
$review = Join-Path $project 'art\recommendations'
New-Item -ItemType Directory -Force -Path $output, $review | Out-Null
Add-Type -AssemblyName System.Drawing
foreach ($entry in $catalog) {
    $path = Join-Path $output ('hombre-{0:D2}.jpg' -f [int]$entry.index)
    if (!(Test-Path -LiteralPath $path)) {
        $url = $entry.imageUrl.Replace('/upload/', '/upload/c_limit,w_1000,h_1000,q_85,f_jpg/')
        Invoke-WebRequest -Uri $url -OutFile $path -UseBasicParsing
    }
}
for ($batch = 0; $batch -lt 4; $batch++) {
    $sheet = New-Object System.Drawing.Bitmap 1200, 660
    $graphics = [System.Drawing.Graphics]::FromImage($sheet)
    $graphics.Clear([System.Drawing.Color]::FromArgb(24,25,28))
    $font = New-Object System.Drawing.Font 'Arial', 16
    for ($slot = 0; $slot -lt 8; $slot++) {
        $index = $batch * 8 + $slot + 1
        if ($index -gt $catalog.Count) { break }
        $source = [System.Drawing.Image]::FromFile((Join-Path $output ('hombre-{0:D2}.jpg' -f $index)))
        $x = ($slot % 4) * 300
        $y = [math]::Floor($slot / 4) * 330
        $scale = [math]::Min(290 / $source.Width, 290 / $source.Height)
        $graphics.DrawImage($source, [int]($x + 5), [int]($y + 5), [int]($source.Width * $scale), [int]($source.Height * $scale))
        $graphics.DrawString(('Foto {0:D2}' -f $index), $font, [System.Drawing.Brushes]::White, [single]($x+8), [single]($y+300))
        $source.Dispose()
    }
    $sheet.Save((Join-Path $review ('review-{0}.jpg' -f ($batch+1))), [System.Drawing.Imaging.ImageFormat]::Jpeg)
    $font.Dispose(); $graphics.Dispose(); $sheet.Dispose()
}
Write-Output ('Prepared {0} photos and 4 review sheets.' -f $catalog.Count)
