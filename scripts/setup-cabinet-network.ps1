param([switch]$ShowSetupPassword)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$keyFile = Join-Path $root 'backend/.local/cabinet-network.key'
$header = Join-Path $root 'iot/firmware/include/lan_demo_secret.h'
$keyExists = Test-Path -LiteralPath $keyFile
$headerExists = Test-Path -LiteralPath $header
if ($keyExists -ne $headerExists) {
    throw 'Only one local key file exists. Restore the matching pair before continuing.'
}
if (!$keyExists) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $key = ([BitConverter]::ToString($bytes)).Replace('-', '').ToLowerInvariant()
    [System.IO.Directory]::CreateDirectory((Split-Path -Parent $keyFile)) | Out-Null
    [System.IO.File]::WriteAllText($keyFile, $key, [System.Text.Encoding]::ASCII)
    [System.IO.File]::WriteAllText($header, "#pragma once`n#define SCCS_LAN_KEY `"$key`"`n", [System.Text.Encoding]::ASCII)
} else {
    $key = ([System.IO.File]::ReadAllText($keyFile)).Trim()
    if ($key -notmatch '^[0-9a-f]{64}$' -or !([System.IO.File]::ReadAllText($header)).Contains($key)) {
        throw 'The local key files do not match.'
    }
}
Write-Host 'Local network keys are ready. Keep both files private.'
if ($ShowSetupPassword) {
    $hmac = [System.Security.Cryptography.HMACSHA256]::new([System.Text.Encoding]::ASCII.GetBytes($key))
    try { $digest = $hmac.ComputeHash([System.Text.Encoding]::ASCII.GetBytes('sccs-ap-setup')) }
    finally { $hmac.Dispose() }
    $password = ([BitConverter]::ToString($digest)).Replace('-', '').ToLowerInvariant().Substring(0, 16)
    Write-Host "Setup Wi-Fi: SCCS-Cabinet-Setup"
    Write-Host "Setup password: $password"
    Write-Host 'Open http://192.168.4.1/setup after connecting to the setup Wi-Fi.'
}
