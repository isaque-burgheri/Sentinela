Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$script:AllowedPermissions = @(
    'android.permission.ACCESS_COARSE_LOCATION',
    'android.permission.ACCESS_FINE_LOCATION',
    'android.permission.BLUETOOTH_SCAN',
    'android.permission.BLUETOOTH_CONNECT',
    'android.permission.POST_NOTIFICATIONS',
    'android.permission.SEND_SMS',
    'android.permission.RECEIVE_SMS',
    'android.permission.CAMERA',
    'android.permission.ACCESS_BACKGROUND_LOCATION'
)

function Resolve-SentinelaAdb([string]$AdbPath) {
    if ($AdbPath) {
        $resolved = (Resolve-Path -LiteralPath $AdbPath).Path
        if (-not (Test-Path -LiteralPath $resolved -PathType Leaf)) { throw 'ADB inválido.' }
        return $resolved
    }
    $command = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    $candidates = @(
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe",
        'D:\Unity\6000.3.28f1\Editor\Data\PlaybackEngines\AndroidPlayer\SDK\platform-tools\adb.exe'
    )
    if ($env:ANDROID_HOME) { $candidates += "$env:ANDROID_HOME\platform-tools\adb.exe" }
    if ($env:ANDROID_SDK_ROOT) { $candidates += "$env:ANDROID_SDK_ROOT\platform-tools\adb.exe" }
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    }
    throw 'ADB não encontrado. Instale Android SDK Platform-Tools ou informe -AdbPath.'
}

function Invoke-SentinelaAdb([string[]]$AdbArguments) {
    $output = & $script:AdbExecutable @AdbArguments 2>&1
    if ($LASTEXITCODE -ne 0) { throw "ADB falhou (código $LASTEXITCODE): $($output -join ' ')" }
    return ($output -join "`n").Trim()
}

function Select-SentinelaDevice([string]$Serial) {
    $listing = Invoke-SentinelaAdb @('devices')
    $online = @($listing -split "`r?`n" | Where-Object { $_ -match '^\S+\s+device\s*$' } | ForEach-Object { ($_ -split '\s+')[0] })
    if ($Serial) {
        if ($online -notcontains $Serial) { throw 'Dispositivo informado ausente, offline ou sem autorização USB.' }
        return $Serial
    }
    if ($online.Count -ne 1) { throw "Esperado um dispositivo autorizado; encontrados $($online.Count). Autorize USB no celular ou informe -Serial." }
    return $online[0]
}

function Invoke-SentinelaDevice([string[]]$DeviceArguments) {
    return Invoke-SentinelaAdb (@('-s', $script:DeviceSerial) + $DeviceArguments)
}

function Test-SentinelaPackage([string]$Package) {
    if ($Package -notmatch '^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$') { throw 'Nome de pacote inválido.' }
}

function Get-SentinelaPermissionState([string]$Dump, [string]$Permission) {
    $pattern = '(?m)^\s*' + [regex]::Escape($Permission) + ':\s+granted=(true|false)\b'
    $match = [regex]::Match($Dump, $pattern)
    if ($match.Success) { return $match.Groups[1].Value -eq 'true' }
    return $false
}

function Save-SentinelaJournal($Journal, [string]$Path) {
    $absolute = [IO.Path]::GetFullPath($Path)
    $directory = [IO.Path]::GetDirectoryName($absolute)
    New-Item -ItemType Directory -Force -Path $directory | Out-Null
    $temporary = "$absolute.tmp"
    $Journal | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $temporary -Encoding UTF8
    Move-Item -LiteralPath $temporary -Destination $absolute -Force
}
