$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$cloudflared = Get-Command cloudflared -ErrorAction SilentlyContinue
if (-not $cloudflared) {
    Write-Host 'cloudflared is required for public access. Install it from:'
    Write-Host 'https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/'
    Start-Process 'https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/downloads/'
    exit 1
}

function Read-StrongPassword([string]$label) {
    $secure = Read-Host "$label (at least 12 characters)" -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $value = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    if ($value.Length -lt 12) {
        throw "$label must be at least 12 characters."
    }
    return $value
}

$adminPassword = Read-StrongPassword 'Admin password'
$kitchenPassword = Read-StrongPassword 'Kitchen password'
if ($adminPassword -ceq $kitchenPassword) {
    throw 'Admin and Kitchen passwords must be different.'
}

$javac = Get-Command javac -ErrorAction SilentlyContinue
$java = Get-Command java -ErrorAction SilentlyContinue
if (-not $javac -or -not $java) {
    throw 'Java JDK 17 or newer is required. Install it, then run this file again.'
}

if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Port 8080 is already in use. Stop the other server, then run this file again.'
}

$sources = Get-ChildItem 'src\main\java\tableturn\*.java' | ForEach-Object { $_.FullName }
& $javac.Source -encoding UTF-8 -d out $sources
if ($LASTEXITCODE -ne 0) {
    throw 'TableTurn compilation failed.'
}

$env:TT_ADMIN_PASS = $adminPassword
$env:TT_KITCHEN_PASS = $kitchenPassword
$server = $null
try {
    $server = Start-Process -FilePath $java.Source `
        -ArgumentList @('-cp', 'out', 'tableturn.Main', '8080') `
        -WorkingDirectory $PSScriptRoot -PassThru -NoNewWindow

    $ready = $false
    for ($i = 0; $i -lt 30; $i++) {
        if ($server.HasExited) {
            throw 'TableTurn server stopped during startup. Check Java and port 8080.'
        }
        try {
            Invoke-RestMethod 'http://127.0.0.1:8080/api/health' -TimeoutSec 2 | Out-Null
            $ready = $true
            break
        } catch {
            Start-Sleep -Seconds 1
        }
    }
    if (-not $ready) {
        throw 'TableTurn did not respond on port 8080.'
    }

    Write-Host ''
    Write-Host 'Starting your public link. Wait for the https://....trycloudflare.com URL below.'
    Write-Host 'Open that exact URL on your phone using mobile data, then open /staff.html to generate public QR codes.'
    Write-Host 'Keep this window and the laptop online while the site is in use. Press Ctrl+C to stop.'
    & $cloudflared.Source tunnel --url 'http://127.0.0.1:8080'
    if ($LASTEXITCODE -ne 0) {
        throw 'Cloudflare Tunnel stopped with an error.'
    }
} finally {
    Remove-Item Env:\TT_ADMIN_PASS -ErrorAction SilentlyContinue
    Remove-Item Env:\TT_KITCHEN_PASS -ErrorAction SilentlyContinue
    if ($server -and -not $server.HasExited) {
        Stop-Process -Id $server.Id
    }
}
