# Modelo de ameaças

## Ativos e fronteiras

Ativos: identidade do proprietário, token web/dispositivo, segredos BLE/SMS, chaves Keystore/assinatura, localização, contatos, registros e disponibilidade dos alertas. Fronteiras: periférico BLE ↔ Android, operadora/SMS ↔ Android, Android ↔ HTTPS/backend, navegador ↔ backend, disco local e exportações. Um computador emprestado e um aparelho já desbloqueado não são ambientes confiáveis.

| Ameaça | Controle pretendido/implementado conforme código | Limite e validação necessária |
|---|---|---|
| Remetente SMS falsificado | Allowlist + chave individual, autorização por comando, anti-replay | SMS trafega pela operadora; segredo comprometido exige revogação. Testar número normalizado/dual SIM. |
| Comando BLE falsificado | HMAC, segredo provisionado fisicamente, sessão aleatória, contador | MAC/nome/RSSI não autenticam. Sem display no chaveiro, provisionamento físico é raiz de confiança. |
| Replay após reconexão/reinício | Sessões/challenges e contadores persistidos quando aplicável | Validar queda de energia, restauração de backup e relógio alterado. |
| Flood de mensagens/rádio | Limites por canal, tamanhos de entrada e tentativas | Jamming e esgotamento de rádio não podem ser eliminados pelo app. |
| Roubo da conta web | Senha derivada com sal, sessão limitada, recuperação offline | Computador emprestado pode registrar teclas. Encerrar sessão e não guardar senha no navegador. |
| CSRF/XSS | Mesma origem, token CSRF, texto escapado, headers de segurança | Revisão de frontend e testes HTTP necessários; HTTPS não resolve XSS. |
| Backend comprometido | Credencial de dispositivo separada, auditoria, confirmação crítica | Servidor autorizado continua sendo fronteira de confiança; revogar/rotacionar credenciais. |
| Comando antigo executado online | TTL e estados pendente/recebido/executado/falha/expirado | Testar expiração após recebimento e ACK atrasado. |
| Corrida entre canais | Fila serial e máquina de estados explícita persistida | Testar lock + SOS + recuperação concorrentes e morte entre estado e efeito. |
| Escalada para VINGANCA | Exclusivo proprietário, reforço, duas etapas, nunca automático | Testar downgrade de estado, replay de confirmação e tentativa por BLE/SMS/contato. |
| Falso positivo em trem/interferência | Grace period + heartbeat + countdown; RSSI auxiliar | Perfil de sensibilidade precisa de ensaios reais; não classificar separação como violência confirmada. |
| Bateria do acessório esgotada | Telemetria de bateria e alerta antecipado | Sem energia não há vibração. Medir curva ADC e consumo; valores de software não comprovam carga. |
| Perda de conectividade | SMS independente da internet; histórico local e fila de sincronização | Sem SIM/serviço não há SMS; sem rede IP não há web; modo avião e blindagem vencem todos. |
| Dados expostos em disco/exportação | Sandbox Android, Keystore, backup desabilitado, exportação explícita | Room não implica criptografia por registro. Banco backend e JSON precisam ACL/criptografia do SO. |
| App morto/force-stop/formatado | Diagnóstico transparente e retomada permitida | Force-stop e reset impedem execução; não existe persistência oculta. |
| Captura indevida | Sem câmera/microfone para evidência nesta etapa | Implementações futuras exigem consentimento, APIs e indicadores, sem bypass. |

## Riscos residuais e revisão

Não há resistência garantida a acesso root, compromisso do sistema, engenharia social, clonagem de SIM, jamming, corte de energia ou extração física de flash do ESP32. BLE HMAC autentica integridade, mas não torna todo payload confidencial; não transmitir localização/segredos em anúncios ou mensagens BLE. Confirmar proteção do link BLE separadamente.

Cada release deve revisar dependências, permissões exportadas, backup Android, TLS, expiração/replay, restrição VINGANCA, logs sem segredo e artefatos de assinatura. Uma revisão de código não substitui teste no dispositivo nem auditoria independente.

O mapa externo do painel só é carregado por solicitação explícita, mas então compartilha coordenadas com OSM; o link Maps também compartilha ao abrir. Exportações JSON são cópias fora da proteção interna. Volumes anteriores ao alarme são persistidos cifrados antes da elevação; a restauração ocorre no encerramento normal ou na próxima abertura do app após queda. Ela não atua enquanto o processo estiver morto. O orçamento SMS é reservado antes de chamar o modem, limita segmentos por mensagem/dia UTC e não promete custo específico; uma falha pode consumir orçamento e um texto reduzido pode perder trechos finais. CDM, retomada automática do serviço, PDF direto, alertas IP a contatos e OTA não estão implementados; ver `IMPLEMENTATION_STATUS.md`.
