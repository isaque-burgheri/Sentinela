<#
.SYNOPSIS
Diagnóstico, instalação e concessões reversíveis do SENTINELA, sem root.
.EXAMPLE
.\scripts\Android.ps1 -Action Diagnose
.EXAMPLE
.\scripts\Android.ps1 -Action Grant -Permissions android.permission.SEND_SMS,android.permission.RECEIVE_SMS
#>
[CmdletBinding()]
param(
    [ValidateSet('Diagnose','Install','Grant','Revoke','Permissions','Logs')]
    [string]$Action = 'Diagnose',
    [string]$AdbPath,
    [string]$Serial,
    [string]$Package = 'br.com.sentinela',
    [string]$Apk,
    [string[]]$Permissions = @(
        'android.permission.ACCESS_COARSE_LOCATION',
        'android.permission.ACCESS_FINE_LOCATION',
        'android.permission.BLUETOOTH_SCAN',
        'android.permission.BLUETOOTH_CONNECT',
        'android.permission.POST_NOTIFICATIONS'
    ),
    [string]$Journal = '',
    [string]$OutputDirectory = ''
)
if (-not $Journal) { $Journal = Join-Path $PSScriptRoot '..\.local\adb-permissions.json' }
if (-not $OutputDirectory) { $OutputDirectory = Join-Path $PSScriptRoot '..\.local\diagnostics' }
. (Join-Path $PSScriptRoot 'Adb.Common.ps1')
Test-SentinelaPackage $Package
$script:AdbExecutable = Resolve-SentinelaAdb $AdbPath
$script:DeviceSerial = Select-SentinelaDevice $Serial

switch ($Action) {
    'Diagnose' {
        $result = [ordered]@{ collectedAt = [DateTimeOffset]::Now.ToString('o') }
        foreach ($item in @(
            @('model','ro.product.model'), @('android','ro.build.version.release'),
            @('api','ro.build.version.sdk'), @('build','ro.build.display.id'),
            @('hyperOs','ro.mi.os.version.name'), @('verifiedBoot','ro.boot.verifiedbootstate'),
            @('bootloaderLocked','ro.boot.flash.locked')
        )) { $result[$item[0]] = Invoke-SentinelaDevice @('shell','getprop',$item[1]) }
        $result['selinux'] = Invoke-SentinelaDevice @('shell','getenforce')
        $result['installed'] = (Invoke-SentinelaDevice @('shell','pm','list','packages',$Package)) -match ('(?m)^package:' + [regex]::Escape($Package) + '$')
        $result['targetModelMatches'] = $result['model'] -match '2511FPC34G|POCO X8 Pro'
        $result['note'] = 'Sem coleta de IMEI, número de telefone, SMS, localização ou serial neste relatório. Dados ADB não validam funcionamento em segundo plano.'
        $result | ConvertTo-Json
    }
    'Install' {
        if (-not $Apk -or -not (Test-Path -LiteralPath $Apk -PathType Leaf)) { throw 'Informe -Apk com APK existente.' }
        if ([IO.Path]::GetExtension($Apk) -ne '.apk') { throw 'Arquivo deve ter extensão .apk.' }
        # Sem -g: permissões sensíveis são concedidas explicitamente depois.
        Invoke-SentinelaDevice @('install','-r',(Resolve-Path -LiteralPath $Apk).Path)
    }
    'Permissions' {
        $dump = Invoke-SentinelaDevice @('shell','dumpsys','package',$Package)
        foreach ($permission in $script:AllowedPermissions) {
            [pscustomobject]@{ Permission = $permission; Granted = Get-SentinelaPermissionState $dump $permission }
        }
    }
    'Grant' {
        foreach ($permission in $Permissions) {
            if ($script:AllowedPermissions -notcontains $permission) { throw "Permissão fora da lista permitida: $permission" }
        }
        if (Test-Path -LiteralPath $Journal) { throw 'Já existe um diário. Revogue-o ou informe outro -Journal para preservar a reversão.' }
        $dump = Invoke-SentinelaDevice @('shell','dumpsys','package',$Package)
        if ($dump -notmatch ('Package \[' + [regex]::Escape($Package) + '\]')) { throw 'Pacote não instalado.' }
        $record = [ordered]@{ version = 1; package = $Package; serial = $script:DeviceSerial; createdAt = [DateTimeOffset]::Now.ToString('o'); changes = @(); failures = @() }
        Save-SentinelaJournal $record $Journal
        # Coarse e fine sempre precedem background, independentemente da ordem de entrada.
        foreach ($permission in $script:AllowedPermissions | Where-Object { $Permissions -contains $_ }) {
            if (Get-SentinelaPermissionState $dump $permission) { Write-Output "$permission já concedida; preservada."; continue }
            $declared = '(?m)^\s*' + [regex]::Escape($permission) + '\s*(?::|$)'
            if ($dump -notmatch $declared) {
                $record.failures += $permission
                Save-SentinelaJournal $record $Journal
                Write-Warning "$permission não declarada pelo APK; ignorada."
                continue
            }
            # Intento persistido antes do grant: uma interrupção permite revogar com segurança.
            $record.changes += $permission
            Save-SentinelaJournal $record $Journal
            try {
                Invoke-SentinelaDevice @('shell','pm','grant',$Package,$permission) | Out-Null
                $current = Invoke-SentinelaDevice @('shell','dumpsys','package',$Package)
                if (-not (Get-SentinelaPermissionState $current $permission)) { throw 'Concessão não confirmada pelo sistema.' }
                Write-Output "$permission concedida e verificada."
            } catch {
                $record.failures += $permission
                Write-Warning "$permission não concedida. Verifique permissão restrita/instalador ou autorização manual. $($_.Exception.Message)"
            }
            Save-SentinelaJournal $record $Journal
        }
        Write-Output "Diário de reversão: $([IO.Path]::GetFullPath($Journal))"
        if ($record.failures.Count -gt 0) { throw 'Há concessões recusadas; consulte avisos. As demais foram registradas para reversão.' }
    }
    'Revoke' {
        $record = Get-Content -LiteralPath $Journal -Raw | ConvertFrom-Json
        if ($record.version -ne 1 -or $record.package -ne $Package -or $record.serial -ne $script:DeviceSerial) { throw 'Diário pertence a outro pacote/dispositivo ou versão desconhecida.' }
        foreach ($permission in $record.changes) {
            if ($script:AllowedPermissions -notcontains $permission) { throw 'Diário contém permissão não permitida.' }
        }
        foreach ($permission in @($record.changes) | Sort-Object -Unique) {
            Invoke-SentinelaDevice @('shell','pm','revoke',$Package,$permission) | Out-Null
            $current = Invoke-SentinelaDevice @('shell','dumpsys','package',$Package)
            if (Get-SentinelaPermissionState $current $permission) { throw "Revogação não confirmada: $permission" }
            Write-Output "$permission revogada e verificada."
        }
        $record | Add-Member -NotePropertyName revertedAt -NotePropertyValue ([DateTimeOffset]::Now.ToString('o')) -Force
        Save-SentinelaJournal $record $Journal
    }
    'Logs' {
        New-Item -ItemType Directory -Force -Path $OutputDirectory | Out-Null
        # Filtro exclusivo do UID do app. Ainda pode conter dados privados; não publica nem envia.
        $dump = Invoke-SentinelaDevice @('shell','dumpsys','package',$Package)
        $uidMatch = [regex]::Match($dump, '(?m)^\s*userId=(\d+)\s*$')
        if (-not $uidMatch.Success) { throw 'UID do app não encontrado; nenhum log coletado.' }
        $log = Invoke-SentinelaDevice @('logcat','-d',('--uid=' + $uidMatch.Groups[1].Value),'-v','threadtime','-t','1000')
        $path = Join-Path $OutputDirectory ('sentinela-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.log')
        $log | Set-Content -LiteralPath $path -Encoding UTF8
        Write-Output "Log privado salvo em $([IO.Path]::GetFullPath($path)). Revise antes de compartilhar."
    }
}
