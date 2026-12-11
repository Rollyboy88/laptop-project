<#
.SYNOPSIS
    Configures Windows for Laptop Key (Wake-on-LAN, Firewall, Pairing Secret, Auto-Start).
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

# 2. Allow Companion Port in Windows Firewall (Any profile so Public/Private Wi-Fi both work)
$ruleName = "Laptop Key Companion Agent (TCP $Port)"
if (-not (Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName $ruleName -Direction Inbound -Protocol TCP -LocalPort $Port -Profile Any -Action Allow | Out-Null
    Write-Host "[+] Firewall rule added for TCP port $Port." -ForegroundColor Green
} else {
    Set-NetFirewallRule -DisplayName $ruleName -Profile Any | Out-Null
    Write-Host "[=] Firewall rule updated for TCP port $Port." -ForegroundColor Gray
}

# 3. Create/Update config.json (UTF-8 without BOM so Python json.loads reads it cleanly)
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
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

# 4. Print connection info for Android app (prefer active physical adapter IP over VirtualBox/WSL)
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

Write-Host ""
Write-Host "=== Enter These Values in Laptop Key Android App ===" -ForegroundColor Magenta
foreach ($adapter in $adapters) {
    $mac = $adapter.MacAddress -replace "-", ":"
    Write-Host "  MAC Address    : $mac  ($($adapter.Name))" -ForegroundColor Cyan
}
Write-Host "  Laptop IP      : $ipv4" -ForegroundColor Cyan
Write-Host "  Port           : $Port" -ForegroundColor Cyan
Write-Host "  Pairing Secret : $PairingSecret" -ForegroundColor Cyan
Write-Host "=====================================================" -ForegroundColor Magenta
Write-Host "Note: Also ensure Wake-on-LAN is enabled in BIOS/UEFI and Fast Startup is disabled if power-on from S5 shutdown is needed." -ForegroundColor Yellow
