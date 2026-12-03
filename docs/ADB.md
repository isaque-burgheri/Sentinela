# Ferramentas Windows / ADB

O script `scripts/Android.ps1` executa apenas ações solicitadas. Aceita `-AdbPath`, `-Serial`, `-Package` (padrão `br.com.sentinela`). Sem `-Serial`, exige exatamente um dispositivo autorizado. A descoberta do ADB considera PATH, SDK local e SDK da Unity existente. Não instala drivers nem altera a política de execução PowerShell.

```powershell
# Na raiz C:\Sentinela
.\scripts\Android.ps1 -Action Diagnose
.\scripts\Android.ps1 -Action Install -Apk .\releases\sentinela-debug.apk
.\scripts\Android.ps1 -Action Permissions
.\scripts\Android.ps1 -Action Grant
.\scripts\Android.ps1 -Action Grant -Permissions android.permission.SEND_SMS,android.permission.RECEIVE_SMS -Journal .\.local\sms-permissions.json
.\scripts\Android.ps1 -Action Grant -Permissions android.permission.ACCESS_BACKGROUND_LOCATION -Journal .\.local\background-permissions.json
.\scripts\Android.ps1 -Action Logs
.\scripts\Android.ps1 -Action Revoke -Journal .\.local\background-permissions.json
.\scripts\Android.ps1 -Action Revoke -Journal .\.local\sms-permissions.json
.\scripts\Android.ps1 -Action Revoke
.\scripts\Test-AdbTools.ps1
```

Os nomes de APK no exemplo devem ser ajustados aos artefatos realmente produzidos. Ative depuração USB e autorize a chave deste computador no aparelho desbloqueado. Se ADB disser `unauthorized`, conclua a confirmação no celular. Para vários dispositivos, informe o serial apenas localmente.

## Comandos e consequências

| Ação | Comandos ADB | Consequência |
|---|---|---|
| Diagnose | `devices`, `getprop` de propriedades selecionadas, `getenforce`, `pm list packages` | Leitura de modelo, versão e estado de proteção. Não inclui IMEI, serial, SMS ou localização no relatório exibido. |
| Install | `install -r arquivo.apk` | Instala/atualiza pacote com assinatura compatível, preservando dados. Não usa `-g`; não desinstala para resolver conflito de assinatura. |
| Permissions | `dumpsys package br.com.sentinela` | Extrai apenas permissões selecionadas; não salva o dump completo. |
| Grant | `pm grant pacote permissão`, seguido de `dumpsys package` | Só permissões declaradas e permitidas na lista do script. Cria diário antes de alterar; concessão verificada, falhas explícitas. |
| Revoke | `pm revoke pacote permissão`, seguido de verificação | Revoga apenas permissões ausentes antes daquela execução e registradas no diário. Pode interromper recursos do app e seu processo. |
| Logs | `logcat -d --uid=UID -v threadtime -t 1000` | Coleta privada e limitada ao UID do app. Não limpa o log, não publica, não coleta logs do sistema inteiro. Ainda pode conter dados pessoais. |

`Grant` padrão solicita apenas localização durante uso, Bluetooth e notificações. SMS, câmera e localização em segundo plano precisam ser informados separadamente. Android pode rejeitar SMS por restrição do instalador: o script informa falha e não força exceções de sistema. Uma concessão `pm grant` não supera todas as políticas da ROM. O diário fica em `.local`, contém serial para impedir reversão no aparelho errado e não deve ser versionado. Ele pode registrar uma tentativa interrompida, permitindo retirar a permissão caso tenha sido efetivada. Não remova diários enquanto precisar desfazer as concessões. Não reutilize um diário para novas concessões.

O script não modifica otimização de bateria, Não Perturbe, autostart HyperOS, Wi-Fi, dados, GPS, Device Owner ou administrador do dispositivo. Configure esses acessos manualmente quando aplicáveis. Para desfazer ajustes manuais, volte às mesmas telas, desative administração `SENTINELA`, remova exclusão de bateria e autostart, e revogue acessos especiais. Não há reset/desbloqueio de bootloader, root, remoção de proteções ou mudança de SELinux.

Os testes de parser não provam execução ADB. `Logs` deve ser usado só quando houver motivo; revise e remova números, coordenadas e tokens antes de compartilhar arquivos. Depuração USB deve ser desativada após a instalação, se não necessária. Documentação: [ADB](https://developer.android.com/tools/adb).
