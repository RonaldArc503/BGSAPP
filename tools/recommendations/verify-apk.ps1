param([string]$ApkPath)
$ErrorActionPreference = 'Stop'
$project = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
if (!$ApkPath) { $ApkPath = Join-Path $project 'app\build\outputs\apk\debug\app-debug.apk' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($ApkPath)
$sha = [Security.Cryptography.SHA256]::Create()
try {
    $photos = Get-ChildItem (Join-Path $project 'feature\facefilter\src\main\assets\haircuts') -File -Filter '*.jpg'
    if ($photos.Count -ne 26) { throw 'Expected 26 reviewed source photos' }
    foreach ($photo in $photos) {
        $entry = $archive.GetEntry('assets/haircuts/' + $photo.Name)
        if (!$entry) { throw ('Missing APK photo: ' + $photo.Name) }
        $stream = $entry.Open()
        try { $actual = [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-', '') } finally { $stream.Dispose() }
        if ($actual -ne (Get-FileHash -LiteralPath $photo.FullName -Algorithm SHA256).Hash) { throw ('Stale APK photo: ' + $photo.Name) }
    }
    if (!$archive.GetEntry('assets/face_landmarker.task')) { throw 'Missing offline face model' }
    $obsolete = $archive.Entries | Where-Object { $_.FullName -match '\.glb$|hair_segmenter\.tflite$|assets/previews/|libfilament|libgltfio' }
    if ($obsolete) { throw ('Obsolete AR resources packaged: ' + ($obsolete.FullName -join ', ')) }
    Write-Output 'PASS: 26 source photos match SHA-256; offline face model present; no 3D models, AR previews, hair segmenter or Filament libraries.'
} finally { $sha.Dispose(); $archive.Dispose() }
