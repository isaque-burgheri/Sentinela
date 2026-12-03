# Roadmap

Prioridades devem ser atualizadas com evidência em `PROGRESS.md`; a presença de uma pasta não conclui uma fase.

| Fase | Critério de saída |
|---|---|
| 0 — Viabilidade | Fontes oficiais, matriz de limites e decisões; conferir modelo/ROM por ADB ainda pendente. |
| 1 — Android básico | APK compilado, bloqueio autorizado, alarme local, lanterna, voz, localização datada, UI e erros reais; ensaio físico. |
| 2 — SMS | Contato/chave individual, permissões por comando, anti-replay persistente, limites, ACK de envio real e dual SIM; ensaio com SIM. |
| 3 — ESP32 | Binário compilado, provisionamento, sessão autenticada, gestos configuráveis, heartbeat, bateria e ACK de execução; ensaio de placa. |
| 4 — Integração | BLE Android/firmware, reconexão, grace/countdown e ausência de falsos positivos aceitável; ensaios sob HyperOS/Doze. |
| 5 — Web | Backend/painel testados, HTTPS real, recuperação sem telefone, fila TTL/ACK, mapa/histórico e telefone integrado. |
| 6 — Segurança | Auditoria de canais/estado, VINGANCA exclusivo reforçado, dados/relatórios, revogação e restauração de efeitos. |
| 7 — Hardware final | BOM cotada, carga/proteção verificadas, consumo medido, dimensões reais e caixinha paramétrica/STL validada. |
| 8 — Validação | Vinte cenários e matriz de background executados; APK release pessoal assinado e backups privados; instalação definitiva aprovada pelo proprietário. |

Expansões posteriores: onboarding mais guiado, envio alternativo de alertas pela internet com destinatários reais, atualização segura de firmware, ampliação de aparelhos, acessibilidade, retenção/rotação de evidências e revisão independente. Não anunciar essas expansões como concluídas.
