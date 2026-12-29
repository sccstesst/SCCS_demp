param(
    [Parameter(Mandatory=$true)][ValidatePattern('^COM[0-9]+$')][string]$Port,
    [ValidateSet('DISABLED','LOW','HIGH')][string]$RelayPolarity = 'DISABLED'
)
$ErrorActionPreference = 'Stop'
if ($Port -notin [System.IO.Ports.SerialPort]::GetPortNames()) {
    throw "Port $Port was not detected. Connect the ESP32 by USB first."
}
$pio = Get-Command pio.exe -ErrorAction SilentlyContinue
if (!$pio) {
    $path = Join-Path $env:USERPROFILE '.platformio/penv/Scripts/pio.exe'
    if (!(Test-Path -LiteralPath $path)) { throw 'Install PlatformIO Core first.' }
} else { $path = $pio.Source }
$envName = switch ($RelayPolarity) {
    'LOW' { 'demo-low' }
    'HIGH' { 'demo-high' }
    default { 'esp32dev' }
}
$firmware = Join-Path (Split-Path -Parent $PSScriptRoot) 'iot/firmware'
Push-Location $firmware
try {
    & $path run -e $envName -t upload --upload-port $Port
    if ($LASTEXITCODE -ne 0) { throw 'Firmware upload failed.' }
} finally { Pop-Location }
