# Decisões técnicas

Registro inicial em 02/12/2026. O código e `PROGRESS.md` determinam o estado de implementação; esta lista registra a arquitetura escolhida.

| ID | Decisão | Motivo / consequência |
|---|---|---|
| ADR-001 | Kotlin, Compose, Android API 36 | UI nativa; alvo Android 16. AGP 8.10.1, Kotlin 2.0.21, Gradle 8.11.1, JDK existente da Unity; confirmar builds. |
| ADR-002 | Room para eventos/localizações; Keystore para credenciais | Dados estruturados locais e chaves não exportáveis. Dados de ocorrência são sensíveis mesmo sem senhas; desabilitar backup e restringir exportações. |
| ADR-003 | Estado persistido e transições serializadas | Evitar corrida entre BLE/SMS/web e recuperar contagem por prazo persistido. Nunca tratar reconexão simples como autorização para encerrar ocorrência. |
| ADR-004 | BLE + HMAC com sessão/contador, provisionamento físico | MAC Bluetooth não é segredo. Pareamento não substitui autenticação do protocolo. Confirmar execução do comando, não apenas escrita GATT. |
| ADR-005 | SMS autenticado por chave individual e anti-replay | Número do remetente é apenas parte da autorização; não incluir segredo permanente no alerta. Limitar tentativas e respostas. |
| ADR-006 | Backend Python/SQLite; painel servido na mesma origem | Baixo custo, instalação pessoal simples e menos dependências. Serviço local por padrão; HTTPS externo obrigatório fora de loopback. |
| ADR-007 | Celular consulta comandos por conexão de saída | Não exige IP fixo ou porta aberta no smartphone. Latência depende de processo, energia e rede; estado pendente sempre explícito. |
| ADR-008 | Comandos com expiração e confirmação pelo dispositivo | Enfileirado não significa executado; expiração impede ação inesperada após longo período offline. |
| ADR-009 | VINGANCA nunca automático; proprietário + duas etapas | Somente proteção reversível e exportação. Sem wipe, corrupção, dano, alteração de partições ou bateria. |
| ADR-010 | Não adotar root, Device Owner, Accessibility ou evasão | Usar APIs públicas e permissões visíveis; manter bootloader, SELinux, Verified Boot e Play Protect. |
| ADR-011 | Inicialização/segundo plano conservadores | CDM/FGS e retomada explícita conforme APIs; sem promessa de execução após force-stop ou formatação. |
| ADR-012 | Sem captura de câmera/microfone nesta etapa | Minimiza privacidade e restrições de segundo plano. Pesquisa documental não constitui implementação. |
| ADR-013 | Hardware provisório antes de caixinha definitiva | Medir placa/módulos, consumo e temperatura; autonomia e orçamento são estimativas até ensaio. |
| ADR-014 | FGS iniciado localmente, `START_NOT_STICKY`; CDM pendente | Versão atual não tenta reiniciar proteção sem ação do proprietário. Reboot notifica retomada; persistir estado não significa manter serviço ativo. |
| ADR-015 | Projeção local SDK API36 por junctions quando Unity contém `android-37.0` | Mantém lint habilitado e preserva SDK compartilhado. Projeção em `%LOCALAPPDATA%\Sentinela\sdk-api36`, somente pacotes necessários. |
| ADR-016 | Assinatura pessoal persistente fora do Git | Build release guarda chave e credencial DPAPI em `%LOCALAPPDATA%\Sentinela\signing`. Backup da chave e senha precisa sobreviver à perda do perfil Windows. |
| ADR-017 | Voz local com WAV incorporado como fallback | `warning.wav` gerado via Windows SAPI pt-BR; Android tenta TTS local e usa WAV padrão se necessário. Personalizar TTS não altera WAV incorporado. |
| ADR-018 | Mapa externo somente por solicitação | Iframe OSM carrega após botão e informa compartilhamento das coordenadas; link Google Maps também depende de abertura. [Incorporação oficial](https://wiki.openstreetmap.org/wiki/Export). |
| ADR-019 | Volume anterior persistido cifrado antes do alarme | Restauração no encerramento normal ou ao abrir após crash; não há agente externo para restaurar enquanto o processo está morto. |
| ADR-020 | Orçamento SMS reservado antes da submissão | Limites por mensagem e dia UTC, sem retry automático; falhas podem consumir reserva. Redução do texto registra sms_truncated e preserva seu início. |
| ADR-021 | Simulações puras independentes de efeitos Android | Cenários exercitam estado e HMAC sem alterar rádio/bateria/SMS; não equivalem a teste de hardware nem injeção de falhas no sistema. |

SMS e painel usam canais independentes: indisponibilidade do backend não deve interromper o comando local e SMS. Toda falha de permissão ou sistema deve produzir resultado incompleto/falha, sem sucesso fictício. Simulação deve permanecer isolada de efeitos reais; testes explícitos de alarme/SMS são ações separadas consentidas.

## Correção solicitada pelo proprietário — SMS simples

Decisão explícita: contatos cadastrados enviam somente STATUS, LOCALIZAR, BLOQUEAR, ESCANDALO, SILENCIO, ROUBADO ou SOS. Sem script, chave ou contador no uso comum, inclusive contatos existentes. Permissões individuais e limites permanecem. Maiúsculas/minúsculas, acentos e espaços externos são normalizados; números brasileiros são comparados integralmente com DDD. VINGANCA e PARAR não são aceitos em SMS simples. S1 assinado permanece como opção avançada. O proprietário priorizou usabilidade emergencial: SMS simples confia no número e perde autenticação criptográfica e proteção contra replay do protocolo S1; falsificação de remetente, SIM swap e comandos atrasados são limitações reais. Esta decisão substitui as instruções anteriores que exigiam assinatura para todos os SMS. Nenhum envio real de teste foi feito pelo agente.

## Modo celular sem acessório e diagnóstico RCS

A pedido do proprietário, a interface atual oculta configuração/armamento do ESP32 e não solicita Bluetooth. Serviço usa BLE somente se bleEnabled estiver explicitamente habilitado (padrão false); modo atual opera por comandos locais/SMS/web, sem detecção automática de afastamento. A captura enviada mostra mudança para Chat RCS após primeiro STATUS: mensagens RCS não geram SMS_RECEIVED e não são comandos SMS do app. O contato deve escolher enviar como SMS/MMS nesta conversa. Não é necessário alterar maiúsculas/minúsculas ou recadastrar contato. Não foi constatado defeito de repetição por esse indício; confirmar novos envios SMS reais.
