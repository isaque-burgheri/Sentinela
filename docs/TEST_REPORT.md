# Plano e relatório de testes

Atualizado em 02/12/2026. **Nenhum teste no POCO/ESP32 físico foi realizado.** Um teste unitário de domínio não certifica alcance Bluetooth, envio por SIM ou execução sob HyperOS. “Necessita validação física” significa que o cenário integral continua não testado.

## Verificações disponíveis no computador

| Verificação | Resultado registrado | Evidência |
|---|---|---|
| Scripts PowerShell: parser, extração granted/denied/missing, rejeição de pacote inválido e vetor HMAC SMS independente | Testado / aprovado | `scripts/Test-AdbTools.ps1`, execução exit 0. |
| Descoberta ADB e dispositivo | Testado / sem dispositivo | ADB da Unity encontrado; diagnóstico recusou corretamente 0 dispositivos autorizados. Nenhuma permissão alterada. |
| Android: builds debug/release, assinatura e lint | Testado / aprovado | Build-Android.ps1 -Release; Gradle BUILD SUCCESSFUL; lint sem erros; assinatura APK v2 verificada. APKs/SHA256 em releases/. |
| Android: testes JVM | Testado / 27 aprovados | 19 DomainTest, 4 PersistenceTest com Robolectric API35, 4 SimulationTest. XML em android/app/build/test-results/testDebugUnitTest/. |
| Firmware: compilação | Testado / aprovado | python -m platformio run, ambiente sentinela-c3; binários/SHA256 em firmware/dist/. Sem placa física. |
| Backend: testes unitários/HTTP | Testado / 23 aprovados | python -m unittest discover -s tests -p backend_test.py -v, exit 0. |
| Painel / JavaScript | Testado no escopo observado / aprovado | node --check aprovado; navegador real: login, STATUS pendente sem aparelho e logout com conta/banco temporários. Mapa com coordenada e tela móvel pendentes. |
| Integração BLE/SMS/web com Android | Necessita validação física | Não há celular autorizado nem ESP32 disponível nesta fase. |

## Vinte cenários obrigatórios

Executar primeiro em simulação. Para testes reais usar um contato que autorizou o teste, ambiente seguro, poucos SMS e alarme curto. Registrar versão do APK/firmware, modelo/ROM, permissões, SIM escolhido, horários, logs sanitizados, esperado/observado e resultado.

| # | Cenário e critério de aprovação | Status integral |
|---|---|---|
| 1 | Trem lotado: simular retirada em ambiente controlado; vibração, bloqueio, última leitura datada, contagem e alerta após prazo. RSSI isolado não dispara. | Necessita validação física |
| 2 | Celular em casa: sair com chaveiro; separar aviso de afastamento da hipótese de furto; cancelar autenticado e revisar perfil. | Necessita validação física |
| 3 | Desconexão temporária: interromper por menos da tolerância; reconectar sem SMS/alarme indevido. | Necessita validação física |
| 4 | ESP32 descarregado: bateria baixa sinalizada; desconexão identificada como risco, sem afirmar furto; testar sem vibração disponível. | Necessita validação física |
| 5 | Ausência de resposta: simular proprietário indisponível, sem agressão real; alertar contatos com linguagem de possibilidade, hora e bateria. | Necessita validação física |
| 6 | SMS autorizado: assinatura e permissão válidas; executar exatamente uma vez; confirmar resultado real, nunca segredo. | Necessita validação física |
| 7 | SMS não autorizado: sem execução, localização ou resposta sensível; aplicar limite. | Necessita validação física |
| 8 | Falsificação: alterar comando/remetente/tag BLE ou SMS; rejeitar e registrar sem segredo. | Necessita validação física |
| 9 | Replay: reenviar mensagem antiga antes/depois de reinício; não executar novamente. | Necessita validação física |
| 10 | Sem internet: bloqueio/alarme local/SMS continuam conforme permissões; telemetria aguarda e sincroniza depois sem duplicar. | Necessita validação física |
| 11 | Sem SIM: SMS informa falha; não confirma envio; web funciona só se houver IP e processo ativo. | Necessita validação física |
| 12 | Reinício: avaliar antes e depois do primeiro desbloqueio; preservar estado, não expor segredos e informar necessidade de rearmar. | Necessita validação física |
| 13 | Tela bloqueada: comando BLE/SMS autenticado; efeitos possíveis executados, falhas específicas registradas. | Necessita validação física |
| 14 | Economia de bateria: tela apagada prolongada, Doze e restrições HyperOS; medir latência/falhas e informar limites. | Necessita validação física |
| 15 | Alarme acidental: SILENCIO autorizado encerra som/lanterna, restaura configurações e preserva proteção. | Necessita validação física |
| 16 | Recuperação: proprietário autentica; termina protocolo, mantém relatório e impede cancelamento não autorizado. | Necessita validação física |
| 17 | Simultâneos: comandos de BLE/SMS/web concorrentes produzem ordem consistente, histórico e nenhum downgrade indevido de VINGANCA. | Necessita validação física |
| 18 | Backend indisponível: app segue local/SMS, painel não inventa ACK, fila/reconexão respeitam TTL. | Necessita validação física |
| 19 | Comando expirado: desconectar até além do TTL, reconectar; rejeitar sem efeito e marcar expirado. | Necessita validação física |
| 20 | VINGANCA indevido: negar automático, BLE, contato não proprietário, uma única etapa e confirmação reaproveitada; permitir só fluxo reforçado do proprietário. | Necessita validação física |

## Matriz adicional de segundo plano

Cada combinação abaixo está **não testada**. Repetir BLE heartbeat, bloqueio, SOS/SMS e comando web; medir prazo esperado e observado, não apenas “app aberto”.

| Condição | O que verificar |
|---|---|
| Tela apagada/bloqueada, app minimizado e removido de recentes | Conexão, serviço/notificação visível, limites de início. Remover recentes não equivale automaticamente a force-stop. |
| Economia de bateria e Doze | Latência de heartbeat, rádio, polling e localização; nenhuma promessa de tempo real. |
| Processo encerrado pelo sistema | Estado persistido, retomada permitida e ausência de envio duplicado. |
| Parada forçada pelo usuário | Bloqueio esperado pelo Android até interação; classificar como bloqueado pelo sistema, sem evasão. |
| Reboot antes/depois do primeiro desbloqueio | Credenciais indisponíveis antes do unlock e retomada correta depois; não reduzir proteção para contornar. |
| Bluetooth/Wi-Fi/dados desligados; sem internet | Ações locais independentes, canal alternativo e status honesto. |
| SIM removido/sem cobertura/dual SIM | Falhas de envio, assinatura escolhida e limite de custo por segmento. |
| Bateria baixa/temperatura alta | Redução/encerramento de lanterna e áudio, localização sem dreno descontrolado. |

Estados de relatório permitidos: testado, aprovado, reprovado, não testado, bloqueado pelo sistema, necessita validação física. Guardar falhas e correções no histórico, sem substituir um resultado reprovado por aprovação não executada.

## Falhas de desenvolvimento corrigidas

Argumento Gradle -P dividido pelo PowerShell; lint incompatível com diretório android-37.0 (resolvido por projeção API36, preservando Unity e mantendo lint); escape de local.properties; hardware opcional no manifesto. Backup e transferência de dados foram excluídos explicitamente.

Revisão de integração corrigiu replay READY, ordenação bond/CCCD/GATT, timeout, callbacks antigos, DISARM, rede bloqueando heartbeat, ACK tardio, recibo antes da execução, deduplicação de eventos e efeitos não repetidos após interrupção. TTL considera relógio do servidor e margem de rede. Essas correções foram compiladas/testadas no escopo JVM/HTTP; BLE e Android reais continuam pendentes.

Atualização SMS simples: 30 testes Android passaram, incluindo 3 novos testes de sintaxe/normalização, rejeição de comandos críticos/texto adicional e comparação integral de número/DDD. Lint sem erros; APK pessoal atualizado no aparelho sem limpar dados. Comando SMS real ainda não ensaiado.
