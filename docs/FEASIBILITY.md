# FASE 0 — viabilidade

Pesquisa em 02/12/2026. Alvo informado pelo proprietário: POCO X8 Pro, 2511FPC34G, Android 16, HyperOS 3.0.309.0, bootloader bloqueado. Essa identificação ainda precisa ser confirmada por ADB. Nenhuma validação física foi realizada nesta fase.

## Conclusão

É viável implementar bloqueio autorizado, alarme local, BLE autenticado, SMS sujeito a permissões, localização e controle remoto de saída. Não é viável garantir execução contínua, sobreviver à formatação, impedir desligamento, habilitar livremente Wi-Fi/dados/GPS ou funcionar após parada forçada com privilégios de um app comum. ADB não transforma o APK em aplicativo de sistema.

O sistema precisa de validação real de suspensão, reinício, interferência e HyperOS antes de ser utilizado como proteção pessoal. Desconexão informa risco de separação; não comprova furto ou agressão.

## Restrições que orientam a arquitetura

- BLE em segundo plano: associação pelo CompanionDeviceManager e presença pelo CompanionDeviceService foram avaliadas e seguem pendentes de implementação. A versão atual usa conexão GATT e serviço visível `connectedDevice`, iniciado pelo proprietário. Uma conexão GATT acaba quando o processo é morto, exigindo recuperação explícita. [Orientação oficial BLE](https://developer.android.com/develop/connectivity/bluetooth/ble/background).
- Serviços: declarar tipos e permissões correspondentes, iniciar por ação do usuário e tratar recusas. `location` precisa de permissão apropriada; iniciação em segundo plano e após boot é restrita. `mediaPlayback`, câmera e outros tipos têm restrições específicas de boot. [Tipos de FGS](https://developer.android.com/develop/background-work/services/fgs/service-types).
- Android 16 aplica quotas a trabalhos iniciados por serviços em primeiro plano; um FGS não é uma isenção geral para trabalhos ou consumo de bateria. [Mudanças em FGS](https://developer.android.com/develop/background-work/services/fgs/changes).
- SMS: `SEND_SMS` e `RECEIVE_SMS` são permissões perigosas e hard-restricted; dependem de allowlist do instalador além da concessão. Instalação pessoal via ADB precisa ser verificada no aparelho, sem prometer distribuição pela Play Store. [Manifest.permission](https://developer.android.com/reference/android/Manifest.permission).
- O localizador precisa guardar precisão e horário de aquisição. A permissão em segundo plano é concedida separadamente nas configurações do Android atual. [Localização em segundo plano](https://developer.android.com/develop/sensors-and-location/location/permissions/background).
- Bloqueio exige administrador ativo com política `force-lock`. Não requer nem autoriza tornar o app Device Owner. [DevicePolicyManager.lockNow](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#lockNow()).
- O Android mantém o aplicativo parado após force-stop até interação do usuário; não haverá tentativa de contornar isso. Morte por pressão de memória é diferente. [Estado stopped](https://developer.android.com/about/versions/15/behavior-changes-all#enhanced-stop-states).
- Antes do primeiro desbloqueio, dados protegidos por credencial não estão disponíveis. O projeto não deve colocar segredos, contatos ou localização em armazenamento desprotegido para contornar essa barreira. [Direct Boot](https://developer.android.com/privacy-and-security/direct-boot).
- Doze restringe CPU/rede e deve ser testado; exclusão de otimização não é garantia de execução. [Doze e App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby).
- O manual oficial HyperOS 3 descreve gerenciamento de permissões e inicialização em segundo plano. Caminhos exatos e eficácia precisam de teste na versão informada. [Manual HyperOS 3](https://www.mi.com/uk/support/user-guide-pdf/generic-user-guide-for-hyperos-3/).

## Ambiente encontrado

Windows; Git, Node e Python 3.12 disponíveis. Java/SDK/ADB inicialmente ausentes do PATH. JDK reutilizável em `D:\Unity\6000.3.28f1\Editor\Data\PlaybackEngines\AndroidPlayer\OpenJDK`; SDK irmão `SDK`, com API 36 e build-tools 36.0.0. Gradle 8.11.1 em cache. Não é necessário instalar Android Studio para compilar por linha de comando. Um pacote Android 37 local não é considerado base válida do projeto.

Configuração de build escolhida: AGP 8.10.1, Kotlin 2.0.21, compileSdk/targetSdk 36. `scripts/Build-Android.ps1` usa temporário local `C:\gtmp` e, ao detectar `android-37.0`, cria projeção SDK API36 por junctions fora do repositório, sem alterar o SDK da Unity nem desativar lint. As versões e o resultado efetivo da compilação constam em `PROGRESS.md` e no relatório de testes.

## Custos e decisões pendentes

Backend próprio Python/SQLite evita cobrança por requisição, mas precisa de computador ligado, backup e acesso HTTPS. Um túnel ou proxy é separado do smartphone; limites gratuitos e termos de hospedagem devem ser conferidos no provedor antes da ativação. Não há hospedagem pública contratada ou configurada por esta fase. SMS pode ter cobrança por segmento; testar poucos destinatários e estabelecer limites de envio. O orçamento de R$ 70 do chaveiro é alvo, não cotação confirmada.

Não implementar captura de câmera/microfone em segundo plano nesta entrega: permissões, indicadores e restrições de início se aplicam. Nenhum recurso de gravação clandestina está autorizado. Exportação atual é JSON, sem PDF direto; atualização do ESP32 é por USB, sem OTA. Alertas por internet a contatos, associação CDM e simulação completa de falhas permanecem pendentes; telemetria no painel não conclui esses requisitos.
