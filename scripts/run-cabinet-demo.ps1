$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
foreach ($port in @(8080, 5173)) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) {
        throw "Port $port is already in use. Stop the existing service first."
    }
}
Push-Location $backend
try {
    & mvn.cmd -q -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'Backend build failed.' }
} finally { Pop-Location }
Push-Location $frontend
try {
    if (!(Test-Path -LiteralPath 'node_modules')) {
        & npm.cmd ci
        if ($LASTEXITCODE -ne 0) { throw 'npm ci failed.' }
    }
} finally { Pop-Location }
$jar = Join-Path $backend 'target/sccs-backend-0.1.0.jar'
$java = (Get-Command java.exe).Source
$server = $null
try {
    $server = Start-Process -FilePath $java -ArgumentList @('-jar', ('"' + $jar + '"'), '--spring.profiles.active=dev', '--server.address=127.0.0.1', '--server.port=8080') `
        -WorkingDirectory $backend -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput (Join-Path $backend 'target/demo-backend.log') `
        -RedirectStandardError (Join-Path $backend 'target/demo-backend-error.log')
    $ready = $false
    for ($i = 0; $i -lt 90; $i++) {
        if ($server.HasExited) { throw 'Backend exited. Check backend/target/demo-backend.log.' }
        $client = [System.Net.Sockets.TcpClient]::new()
        try { $client.Connect('127.0.0.1', 8080); $ready = $true } catch {} finally { $client.Dispose() }
        if ($ready) { break }
        Start-Sleep -Seconds 1
    }
    if (!$ready) { throw 'Backend did not start in time.' }
    Write-Host 'Open http://127.0.0.1:5173 . Press Ctrl+C to stop.'
    Push-Location $frontend
    try { & node.exe node_modules/vite/bin/vite.js --host 127.0.0.1 --port 5173 --strictPort }
    finally { Pop-Location }
} finally {
    if ($server -and !$server.HasExited) { Stop-Process -Id $server.Id }
}
