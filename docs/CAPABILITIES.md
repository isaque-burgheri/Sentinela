# Matriz de capacidades — Android 16 / HyperOS 3

Pesquisa documental em 02/12/2026. **Todas as linhas necessitam validação física no POCO informado.** “Disponível” descreve a API, não um teste aprovado nem uma funcionalidade já concluída. A concessão via ADB depende de o APK declarar a permissão e de o sistema permitir a concessão.

| Recurso | Classificação | Condições e limites |
|---|---|---|
| Enviar/receber SMS | Autorização manual / ADB compatível | `SEND_SMS`, `RECEIVE_SMS`, allowlist de permissões restritas do instalador; SIM ativo e rede. Não requer leitura da caixa de SMS. |
| Localização durante uso | Autorização manual / ADB compatível | Coarse/fine; usuário pode conceder precisão reduzida. GPS desligado, interiores e trem afetam disponibilidade. |
| Localização em segundo plano | Autorização manual / ADB compatível | Background separada; FGS de localização e condições de início. Não assegura frequência exata. |
| BLE | Autorização manual / ADB compatível | `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`; CDM associa, mas não autentica comandos por si. |
| Notificações | Autorização manual / ADB compatível | `POST_NOTIFICATIONS`; notificação de proteção visível e identificável. |
| Serviço em primeiro plano | Disponível normalmente, condicionado | Tipo declarado, permissões e regras de início; notificações; não impede encerramento. |
| Reinício | Disponível normalmente, condicionado | Receiver de boot e regras de FGS. Antes de desbloquear, sem segredos no armazenamento protegido. Pode exigir rearmar pelo app. |
| Administração de dispositivo | Autorização manual | Ativar apenas política `force-lock`; proprietário pode revogar. Não configura Device Owner. |
| Bloquear tela | Autorização manual | `DevicePolicyManager.lockNow()` com administrador ativo. Sem admin, registrar falha; não confirmar bloqueio. |
| Lanterna | Autorização manual / ADB compatível | Câmera/permissão apropriada, flash existente e livre. Pode falhar por uso, bateria ou temperatura. |
| Volume mídia/alarme | Disponível normalmente, condicionado | `MODIFY_AUDIO_SETTINGS`; limites de volume, rota Bluetooth, áudio e Não Perturbe. Restaurar valor anterior quando possível. |
| Não Perturbe | Autorização manual | Acesso especial a políticas. Android 15+ aplica regras próprias do app, com exceções documentadas; não supor controle global. |
| Excluir otimização de bateria | Autorização manual | Abrir configuração apropriada. Não garante sobrevivência ao gerenciador HyperOS. Scripts não alteram whitelist global. |
| Inicialização automática HyperOS | Ainda não validado | Habilitação manual em Apps > Inicialização em segundo plano; caminho pode variar. Sem API pública universal para impor. |
| Ligar/desligar Wi-Fi automaticamente | Privilégios de sistema / exceções gerenciadas | App comum com target moderno não pode usar `setWifiEnabled`; abrir painel para ação do usuário. ADB conectado pode ter recursos próprios, não transferíveis ao APK. |
| Ligar/desligar dados móveis | Privilégios de sistema/operadora | `MODIFY_PHONE_STATE` ou privilégios de operadora; não concedível por `pm grant` comum. |
| Ligar/desligar localização global | Privilégios de sistema/Device Owner | App comum abre configurações; projeto não transforma celular pessoal em dispositivo gerenciado. |
| Sobreviver a force-stop | Indisponível como garantia | Requer interação do usuário para sair do estado parado; não contornar. |
| Sobreviver à formatação | Indisponível | APK, dados locais e chaves podem desaparecer. FRP e localizadores oficiais são complementares. |
| Impedir desligamento, retirada de SIM ou isolamento de rádio | Indisponível como garantia | Nenhum aplicativo comum impede ação física e perda de energia/rede. |
| Captura secreta de áudio/vídeo | Não implementado | Somente APIs oficiais, consentimento e indicadores; captura em segundo plano é restrita. |

Fontes: [permissões](https://developer.android.com/reference/android/Manifest.permission), [BLE](https://developer.android.com/develop/connectivity/bluetooth/ble/background), [FGS](https://developer.android.com/develop/background-work/services/fgs/service-types), [localização](https://developer.android.com/develop/sensors-and-location/location/permissions/background), [bloqueio](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#lockNow()), [Wi-Fi](https://developer.android.com/reference/android/net/wifi/WifiManager#setWifiEnabled(boolean)), [dados móveis](https://developer.android.com/reference/android/telephony/TelephonyManager#setDataEnabledForReason(int,%20boolean)), [localização global](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setLocationEnabled(android.content.ComponentName,%20boolean)), [Não Perturbe](https://developer.android.com/reference/android/app/NotificationManager#setInterruptionFilter(int)), [HyperOS](https://www.mi.com/uk/support/user-guide-pdf/generic-user-guide-for-hyperos-3/).

## Escolha implementada nesta versão

O app declara os tipos FGS `connectedDevice|location|mediaPlayback` e inicia o serviço pela interface após autenticação. A localização só é adicionada ao serviço quando já autorizada. O serviço usa `START_NOT_STICKY`; boot publica orientação para abrir o app depois do desbloqueio, sem retomada automática. CompanionDeviceManager e CompanionDeviceService estão avaliados, **não implementados**. Alterações de Não Perturbe, Wi-Fi/dados/GPS e restrições gerenciadas adicionais não são funções do APK atual. Veja [status por requisito](IMPLEMENTATION_STATUS.md).
