<#
.SYNOPSIS
    Configures Windows for Laptop Key:
    - Enables Wake-on-LAN on active network adapters
    - Opens TCP & UDP port 8765 in Windows Firewall (Any profile)
    - Installs & registers LaptopKeyCredProvider.dll for real Win+L fingerprint/password unlock
    - Saves UTF-8 (no BOM) config.json and prints connection details
    Run in PowerShell as Administrator.
#>

param(
    [int]$Port = 8765,
    [string]$PairingSecret = ""
)

$ErrorActionPreference = "Continue"

function Assert-Admin {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = New-Object Security.Principal.WindowsPrincipal($identity)
    if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        Write-Host "[!] Please run PowerShell as Administrator and re-run this script." -ForegroundColor Yellow
        exit 1
    }
}

Assert-Admin

Write-Host "=== Laptop Key Windows Setup ===" -ForegroundColor Cyan

# 1. Enable Wake-on-LAN on active physical adapters
$adapters = Get-NetAdapter | Where-Object { $_.Status -eq "Up" -and $_.HardwareInterface -eq $true }
foreach ($adapter in $adapters) {
    Write-Host "Configuring adapter: $($adapter.Name) ($($adapter.MacAddress))" -ForegroundColor White
    try {
        Enable-NetAdapterPowerManagement -Name $adapter.Name -WakeOnMagicPacket -ErrorAction SilentlyContinue
        Set-NetAdapterAdvancedProperty -Name $adapter.Name -RegistryKeyword "*WakeOnMagicPacket" -RegistryValue 1 -ErrorAction SilentlyContinue
        Set-NetAdapterAdvancedProperty -Name $adapter.Name -DisplayName "Wake on Magic Packet" -DisplayValue "Enabled" -ErrorAction SilentlyContinue
    } catch {}
}

# 2. Allow Companion TCP & UDP Port in Windows Firewall (Any profile)
$tcpRule = "Laptop Key Companion Agent (TCP $Port)"
if (-not (Get-NetFirewallRule -DisplayName $tcpRule -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName $tcpRule -Direction Inbound -Protocol TCP -LocalPort $Port -Profile Any -Action Allow | Out-Null
} else {
    Set-NetFirewallRule -DisplayName $tcpRule -Profile Any | Out-Null
}
$udpRule = "Laptop Key Companion Agent (UDP $Port)"
if (-not (Get-NetFirewallRule -DisplayName $udpRule -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName $udpRule -Direction Inbound -Protocol UDP -LocalPort $Port -Profile Any -Action Allow | Out-Null
} else {
    Set-NetFirewallRule -DisplayName $udpRule -Profile Any | Out-Null
}
Write-Host "[+] Firewall rules ready for TCP & UDP port $Port." -ForegroundColor Green

# 3. Install Windows Credential Provider DLL (for real Win+L lock screen unlock)
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$dllSource = Join-Path $scriptDir "LaptopKeyCredProvider.dll"
$dllDest = "$env:SystemRoot\System32\LaptopKeyCredProvider.dll"
$clsid = "{7E4B2A91-3C8F-4A1D-9B2E-5F8A1C4D7E20}"

if (Test-Path $dllSource) {
    Copy-Item -Path $dllSource -Destination $dllDest -Force
    New-Item -Path "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Authentication\Credential Providers\$clsid" -Force | Out-Null
    Set-ItemProperty -Path "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Authentication\Credential Providers\$clsid" -Name "(Default)" -Value "LaptopKeyCredProvider"

    New-Item -Path "HKLM:\SOFTWARE\Classes\CLSID\$clsid" -Force | Out-Null
    Set-ItemProperty -Path "HKLM:\SOFTWARE\Classes\CLSID\$clsid" -Name "(Default)" -Value "LaptopKeyCredProvider"

    New-Item -Path "HKLM:\SOFTWARE\Classes\CLSID\$clsid\InprocServer32" -Force | Out-Null
    Set-ItemProperty -Path "HKLM:\SOFTWARE\Classes\CLSID\$clsid\InprocServer32" -Name "(Default)" -Value $dllDest
    Set-ItemProperty -Path "HKLM:\SOFTWARE\Classes\CLSID\$clsid\InprocServer32" -Name "ThreadingModel" -Value "Apartment"
    Write-Host "[+] Installed & registered LaptopKeyCredProvider.dll for Win+L unlock." -ForegroundColor Green
} else {
    Write-Host "[!] LaptopKeyCredProvider.dll not found in $scriptDir (Win+L unlock will not be available)." -ForegroundColor Yellow
}

# 4. Create/Update config.json (UTF-8 without BOM)
$configFile = Join-Path $scriptDir "config.json"
if ([string]::IsNullOrWhiteSpace($PairingSecret)) {
    if (Test-Path $configFile) {
        $existing = Get-Content $configFile -Raw | ConvertFrom-Json
        $PairingSecret = $existing.secret
    } else {
        $bytes = New-Object byte[] 16
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        $PairingSecret = ($bytes | ForEach-Object { $_.ToString("x2") }) -join ""
    }
}

$configJson = (@{
    port = $Port
    secret = $PairingSecret
} | ConvertTo-Json)
[System.IO.File]::WriteAllText($configFile, $configJson)
Write-Host "[+] Saved configuration to $configFile" -ForegroundColor Green

# 5. Print connection info for Android app (prefer active physical adapter IP)
$ipv4 = $null
foreach ($adapter in $adapters) {
    $cand = (Get-NetIPAddress -InterfaceIndex $adapter.ifIndex -AddressFamily IPv4 -ErrorAction SilentlyContinue | Where-Object {
        $_.IPAddress -notlike "127.*" -and $_.IPAddress -notlike "169.254.*"
    } | Select-Object -First 1).IPAddress
    if ($cand) { $ipv4 = $cand; break }
}
if (-not $ipv4) {
    $ipv4 = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object {
        $_.IPAddress -notlike "127.*" -and $_.IPAddress -notlike "169.254.*" -and $_.PrefixOrigin -ne "WellKnown"
    } | Select-Object -First 1).IPAddress
}

$winUser = "$env:USERDOMAIN\$env:USERNAME"

Write-Host ""
Write-Host "=== Enter These Values in Laptop Key Android App ===" -ForegroundColor Magenta
foreach ($adapter in $adapters) {
    $mac = $adapter.MacAddress -replace "-", ":"
    Write-Host "  MAC Address      : $mac  ($($adapter.Name))" -ForegroundColor Cyan
}
Write-Host "  Laptop IP        : $ipv4" -ForegroundColor Cyan
Write-Host "  Port             : $Port" -ForegroundColor Cyan
Write-Host "  Pairing Secret   : $PairingSecret" -ForegroundColor Cyan
Write-Host "  Windows Username : $winUser" -ForegroundColor Cyan
Write-Host "=====================================================" -ForegroundColor Magenta
Write-Host "Note: Enter your Windows Account Password (not PIN) in app Settings for Win+L fingerprint unlock." -ForegroundColor Yellow
