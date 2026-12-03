# Progresso do SENTINELA

Atualização: 02/12/2026. Versão 0.1.0 experimental. Implementações e artefatos reais; o sistema completo ainda não está validado para proteção pessoal. Situação dos 27 requisitos em `IMPLEMENTATION_STATUS.md`.

## Concluído e verificado

- Especificação original preservada integralmente em `docs/SPECIFICATION.md`.
- Fase 0 documental: fontes oficiais Android/Google/Xiaomi, matriz de capacidades e restrições; decisões em `DECISIONS.md`.
- Scripts de diagnóstico, instalação, concessão explícita/reversão por diário e logs limitados ao UID em `scripts/Android.ps1`.
- Gerador offline de mensagem SMS autenticada em `scripts/New-SmsCommand.ps1`, sem envio nem chave em argumento.
- `scripts/Test-AdbTools.ps1`: parser de todos os scripts, extração de permissão, validação de pacote e vetor HMAC SMS independente passaram, exit 0.
- Diagnóstico real encontrou ADB do SDK Unity, mas **zero dispositivos autorizados**. Nenhuma configuração do smartphone foi alterada.
- Manuais de instalação/uso, modelo de ameaças, checklist nativo, plano de vinte cenários e matriz de segundo plano escritos.

## Implementado em software

- Android Kotlin/Compose/Room/Keystore: estado/prazo persistentes, eventos cifrados, biometria/credencial, bloqueio oficial, sirene/voz WAV offline/TTS, lanterna lenta opcional, localização datada/periódica, contatos SMS HMAC/replay/orçamento, descoberta/configuração BLE, simulação isolada e JSON.
- FGS visível iniciado localmente: BLE e rede separados, heartbeat/tolerância/contagem, reconexão e confirmação de resultado. Retomada manual após encerramento/reboot; sem evasão de force-stop. CDM avaliado, não implementado.
- Firmware ESP32-C3 compilado: segredo provisionado por USB, bonding cifrado, HMAC/sessão/contadores, gestos configuráveis, heartbeat, bateria em mV e ACK. Atualização USB; sem OTA/deep sleep/NVS cifrada.
- Backend/painel: scrypt/sessões/CSRF, recuperação offline, token distinto do dispositivo, fila TTL/ACK, VINGANCA em duas etapas, histórico/JSON e mapa OSM sob solicitação. Contatos web ainda independentes da configuração SMS Android.
- Hardware preliminar com BOM, circuito funcional, pinagem, proteção/carga externa e caixa paramétrica; sem dimensões finais nem medições.

Implementado não equivale a validado no POCO/ESP32. LOCALIZAR confirma solicitação assíncrona; SMS confirma submissão e registra resultado do modem separadamente, sem prometer entrega.

## Ambiente confirmado

Windows, Git, Node e Python 3.12. JDK e SDK da Unity em `D:\Unity\6000.3.28f1\Editor\Data\PlaybackEngines\AndroidPlayer\`; API/build-tools 36 e Gradle 8.11.1 disponíveis. AGP 8.10.1 / Kotlin 2.0.21 / target 36 escolhidos. Temporário de build local `C:\gtmp` quando necessário.

## Bloqueios físicos/externos

- Smartphone precisa ser conectado/autorizado por USB; identificação POCO e HyperOS é informada pelo usuário, não validada.
- Nenhum ESP32, montagem, bateria, autonomia, alcance ou teste de vibração foi validado fisicamente.
- Permissões SMS restritas e funcionamento com SIM/dual SIM precisam de teste real.
- Segundo plano, force-stop, reboot, Doze, tela bloqueada e limitações HyperOS não foram ensaiados.
- Endereço HTTPS, hospedagem e credenciais pessoais dependem da configuração do proprietário; não há implantação pública documentada.
- Chave pessoal foi gerada fora do repositório em `%LOCALAPPDATA%\Sentinela\signing\`; senha local protegida por DPAPI. É necessário backup privado recuperável; o XML DPAPI depende deste usuário Windows.
- Caixinha definitiva, preço até R$ 70 e autonomia dependem de peças e medições reais.

## Próxima continuidade

1. Ler resultados finais abaixo e relatório de testes; corrigir falhas de build antes de instalar.
2. Conectar POCO desbloqueado, autorizar ADB e executar diagnóstico somente leitura.
3. Instalar APK debug, conferir permissões uma a uma e executar simulação/testes curtos autorizados.
4. Provisionar ESP32 fisicamente; ensaiar protocolo/ACK e desconexões controladas.
5. Configurar HTTPS e conta de recuperação; testar fila/TTL com telefone real.
6. Executar os vinte cenários e matriz de background; registrar limitações antes de instalação definitiva.

## Resultados finais da sessão

| Verificação | Resultado |
|---|---|
| `scripts/Build-Android.ps1 -Release` | Build debug/release aprovado; lint debug e lintVital release executados sem suprimir análise. APK pessoal verificado por apksigner v2. |
| Testes Android | 27 aprovados: 19 domínio/autorização/HMAC, 4 persistência/manifesto via Robolectric API35 e 4 simulação. Sem emulador/celular. |
| Lint | Sem erros; avisos de dependências, compatibilidade e convenções permanecem no relatório. Não é auditoria independente. |
| Firmware | `python -m platformio run` aprovado, ambiente sentinela-c3. espressif32 6.12.0 / Arduino 2.0.17 / NimBLE 2.3.6. Binários/SHA256 em firmware/dist/. |
| Backend | 23 testes aprovados: `python -m unittest discover -s tests -p backend_test.py -v`, exit 0; inclui HTTP real, auth/CSRF/TTL/ACK/replay/recuperação. |
| JavaScript / PowerShell | node --check aprovado; Test-AdbTools aprovado para parser, permissões, entrada inválida e vetor HMAC independente. |
| Navegador real | Login, painel, STATUS pendente sem dispositivo e logout verificados com banco/conta temporários. Sem telemetria real; serviço temporário encerrado. Mapa com coordenada e responsividade móvel não ensaiados. |
| ADB/placa | Zero telefones autorizados; nenhum ESP32 identificado. Nenhuma instalação, concessão, gravação ou validação física. |

Artefatos: `releases/sentinela-0.1.0-debug.apk`, `sentinela-0.1.0-personal.apk`, `SHA256SUMS-android.txt`; firmware em `firmware/dist/`. Debug e pessoal usam certificados diferentes. Binários são entregues localmente e ignorados pelo Git; fontes/build/checksums são versionados.

Falhas de build corrigidas: argumento -P dividido pelo PowerShell, parsing do diretório android-37.0 pelo lint, escape de local.properties e declaração de hardware opcional. O script reutiliza os pacotes API36 via junctions em `%LOCALAPPDATA%\Sentinela\sdk-api36`, mantendo lint ativo e SDK Unity intacto. Nenhum script auxiliar oculto é necessário.

Revisão de integração corrigiu replay READY, espera por bond/CCCD, fila GATT/timeouts/callbacks antigos, DISARM com prazo de confirmação, rede separada do heartbeat, ACK tardio, recibo antes de execução, IDs estáveis de eventos e não repetição de efeitos após interrupção. TTL usa relógio do servidor e margem de rede.

Pendências de software explícitas: CDM, todos os painéis/telas dedicados previstos, perfis nomeados de sensibilidade, alertas alternativos diretos aos contatos pela internet, provisionamento SMS pelo painel, SMS VINGANCA, retry SMS, PDF direto e captura de evidências por câmera/microfone. JSON real está implementado; Android exporta até 10.000 eventos. Estado persiste, efeitos/serviço não sobrevivem garantidamente a encerramento. Volumes anteriores são cifrados e restaurados ao parar normalmente ou reabrir o app após crash; não há ação enquanto morto.

Próxima etapa depende de conectar/autorizar POCO, disponibilizar ESP32/montagem e escolher host/HTTPS/credenciais. Os vinte cenários e a matriz de background continuam necessitando validação física. Não depender do sistema antes desses ensaios.

## Conexão física — 02/12/2026
ADB autorizado confirmou modelo 2511FPC34G, Android16/API36, HyperOS OS3.0, Verified Boot green, bootloader bloqueado e SELinux Enforcing. Instalação do APK pessoal recusada: INSTALL_FAILED_USER_RESTRICTED (Install canceled by user). App não instalado; nenhuma permissão concedida ou função antifurto acionada. Necessário proprietário permitir instalação USB/confirmar aviso no telefone. Corrigida inicialização dos caminhos padrão do script Android.ps1 no Windows PowerShell5.1.


Instalação repetida a pedido do proprietário: APK pessoal instalado via ADB com Success. Aplicativo aberto para configuração manual; funções de bloqueio, SMS, sirene e BLE ainda não validadas.


Configuração inicial via ADB: localização aproximada/precisa concedidas e verificadas; Bluetooth scan/connect e notificações já estavam autorizados, preservados. Diário reversível em .local/adb-permissions.json (não versionado). SMS, câmera e localização em segundo plano ainda não autorizados. Bloqueio/áudio/SMS/BLE físicos ainda não ensaiados.


## Correção solicitada pelo proprietário — SMS simples

Decisão explícita: contatos cadastrados enviam somente STATUS, LOCALIZAR, BLOQUEAR, ESCANDALO, SILENCIO, ROUBADO ou SOS. Sem script, chave ou contador no uso comum, inclusive contatos existentes. Permissões individuais e limites permanecem. Maiúsculas/minúsculas, acentos e espaços externos são normalizados; números brasileiros são comparados integralmente com DDD. VINGANCA e PARAR não são aceitos em SMS simples. S1 assinado permanece como opção avançada. O proprietário priorizou usabilidade emergencial: SMS simples confia no número e perde autenticação criptográfica e proteção contra replay do protocolo S1; falsificação de remetente, SIM swap e comandos atrasados são limitações reais. Esta decisão substitui as instruções anteriores que exigiam assinatura para todos os SMS. Nenhum envio real de teste foi feito pelo agente.

SMS simples: build debug/release e lint aprovados, 30 testes Android aprovados (3 novos casos de comandos, rejeições e número completo). APK pessoal atualizado no POCO com adb install -r: Success, sem limpar dados; aplicativo reaberto. Recebimento/resposta ao SMS real da esposa ainda pendente; nenhum SMS enviado pelo agente. Localização em segundo plano também concedida e verificada no diário .local/adb-permissions-phone.json; SMS e câmera já estavam autorizados.

## Modo celular sem acessório e diagnóstico RCS

A pedido do proprietário, a interface atual oculta configuração/armamento do ESP32 e não solicita Bluetooth. Serviço usa BLE somente se bleEnabled estiver explicitamente habilitado (padrão false); modo atual opera por comandos locais/SMS/web, sem detecção automática de afastamento. A captura enviada mostra mudança para Chat RCS após primeiro STATUS: mensagens RCS não geram SMS_RECEIVED e não são comandos SMS do app. O contato deve escolher enviar como SMS/MMS nesta conversa. Não é necessário alterar maiúsculas/minúsculas ou recadastrar contato. Não foi constatado defeito de repetição por esse indício; confirmar novos envios SMS reais.

Atualização modo celular: build debug/release, 30 testes Android e lint aprovados. APK pessoal instalado por adb install -r com Success, cadastro preservado e app reaberto. Teste SMS/MMS repetido pelo contato ainda pendente.

## Backup recuperavel da assinatura — 03/12/2026

Criado recovery/signing-backup.enc com AES-256-GCM e Scrypt, senha escolhida pelo proprietario em janela local. Contem chave e senha de assinatura cifradas; nao depende do DPAPI antigo para recuperar. Restauracao real conferida em memoria contra chave/senha originais antes da gravacao; testes de senha incorreta/adulteracao aprovados. Restauracao completa em outro Windows ainda nao ensaiada. Senha de recuperacao nao foi registrada no chat, Git ou arquivos. Instrucoes em recovery/README.md; guardar senha separadamente do PC/repositorio.
