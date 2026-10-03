$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Drawing
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
$names=@('fade','textured_crop','quiff','curly_fade','side_part','pompadour','buzz_cut','beard_fade')
$titles=@('Mid Fade','Crop texturizado','Quiff','Rizos + Fade','Peinado lateral','Pompadour','Buzz Cut','Barba degradada')
$sheet=[Drawing.Bitmap]::new(1200,860)
$graphics=[Drawing.Graphics]::FromImage($sheet)
$graphics.Clear([Drawing.Color]::FromArgb(21,23,26))
$font=[Drawing.Font]::new('Segoe UI',13)
for($i=0;$i -lt $names.Count;$i++) {
    $path=Join-Path $root ('art\hair\renders\'+$names[$i]+'-glb-check.png')
    if(-not(Test-Path -LiteralPath $path)) { $path=Join-Path $root ('art\hair\renders\'+$names[$i]+'-threequarter.png') }
    $img=[Drawing.Image]::FromFile($path)
    $x=($i%4)*300;$y=[Math]::Floor($i/4)*430
    $graphics.DrawImage($img,[int]($x+5),[int]($y+4),290,363)
    $graphics.DrawString($titles[$i],$font,[Drawing.Brushes]::Wheat,[single]($x+16),[single]($y+378))
    $img.Dispose()
}
$sheet.Save((Join-Path $root 'art\hair\catalog-review.jpg'),[Drawing.Imaging.ImageFormat]::Jpeg)
$graphics.Dispose();$sheet.Dispose();$font.Dispose()
