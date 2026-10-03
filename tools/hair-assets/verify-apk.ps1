param([string]$ApkPath)
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\..'))
if(-not $ApkPath) {$ApkPath=Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive=[IO.Compression.ZipFile]::OpenRead($ApkPath)
$sha=[Security.Cryptography.SHA256]::Create()
try {
    $checked=0
    foreach($folder in @('models','previews')) {
        $assetPath=Join-Path $root ('feature\facefilter\src\main\assets\'+$folder)
        foreach($file in Get-ChildItem -LiteralPath $assetPath -File | Where-Object {$_.Extension -in @('.glb','.png')}) {
            $entry=$archive.GetEntry('assets/'+$folder+'/'+$file.Name)
            if(-not $entry) {throw "Missing APK asset: $($file.Name)"}
            $stream=$entry.Open()
            try {$actual=[BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-','')} finally {$stream.Dispose()}
            if($actual -ne (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash) {throw "Stale APK asset: $($file.Name)"}
            $checked++
        }
    }
    if($checked -ne 17) {throw "Expected 9 GLB + 8 thumbnails, found $checked"}
    Write-Output "PASS: all 17 packaged models/previews match the final sources by SHA-256."
} finally {$sha.Dispose();$archive.Dispose()}
