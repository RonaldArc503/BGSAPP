param([Parameter(Mandatory=$true)][string]$Serial)
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
# No screenshots, face labels or landmark values are printed or retained.
$remoteFile = '/sdcard/guerrero-ui-qa.xml'
try {
    & $adb -s $Serial shell uiautomator dump $remoteFile 2>$null | Out-Null
    $raw = (& $adb -s $Serial exec-out cat $remoteFile) -join ''
    [xml]$tree = $raw
    $nodes = @($tree.SelectNodes('//node'))
    $catalogPath = Join-Path $PSScriptRoot '..\..\feature\facefilter\src\main\java\com\ronaldcolocho\guerrerobarbershop\facefilter\HaircutPhotoCatalog.kt'
    $titles = @(Get-Content $catalogPath | ForEach-Object { if ($_ -match '^\s+"([^"]+)", "[^"]+", setOf') { $Matches[1] } })
    $photoNodes = @($nodes | Where-Object { $_.'content-desc' -in $titles })
    $allowed = '^(Cortes para mi rostro|Tu próximo corte|Permitir cámara|Volver|Cerrar|Corregir|Reintentar|Tu referencia de corte|Coloca tu rostro frente a la cámara|Mira de frente y mantén la cabeza recta|Acércate un poco a la cámara|Aléjate un poco de la cámara|Centra todo tu rostro en la cámara|Mantente quieto un momento|Estimación lista · explora tus cortes|Debe aparecer una sola persona|Mientras se usa la aplicación|Solo esta vez)$'
    [pscustomobject]@{
        appVisible = @($nodes | Where-Object { $_.package -eq 'com.ronaldcolocho.guerrerobarbershop' }).Count -gt 0
        hasRecommendationGrid = @($nodes | Where-Object { $_.text -match '\d+ cortes recomendados' }).Count -gt 0
        hasEstimate = @($nodes | Where-Object { $_.text -match '^Rostro ' }).Count -gt 0
        imageNodes = $photoNodes.Count
        photoLoadErrors = @($nodes | Where-Object { $_.text -eq 'Foto no disponible' }).Count
        controls = @($nodes | Where-Object { $_.text -match $allowed } | Select-Object text,bounds,enabled)
        images = @($photoNodes | Select-Object bounds)
    } | ConvertTo-Json -Depth 4 -Compress
} finally {
    & $adb -s $Serial shell rm -f $remoteFile
}
