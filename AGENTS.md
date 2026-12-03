# Instruções do projeto

- Responder ao proprietário em português, com o mínimo de palavras necessário.
- Leia `docs/SPECIFICATION.md`, `docs/PROGRESS.md`, `docs/DECISIONS.md` e `SECURITY.md` antes de continuar.
- Planeje e execute; delegue trabalho independente quando útil. Revise integração e alterações antes de concluir.
- Prefira Sol para implementação; Luna para pesquisas/resumos simples; Astra apenas quando necessário.
- Preserve a especificação original. Atualize progresso, decisões, changelog e relatório de testes com evidência real.
- Android 16 / POCO X8 Pro / HyperOS 3 é o alvo. Consulte fontes oficiais atuais, não invente APIs ou privilégios ADB.
- Não declarar teste físico sem aparelho/placa reais. Distinguir build, teste unitário e validação em hardware.
- Sem root, desbloqueio, wipe, Device Owner, evasão, FRP bypass ou desativação das proteções Android.
- VINGANCA exige proprietário, autenticação reforçada e duas etapas; nunca BLE/automação simples nem dano/apagamento.
- Segredos e chaves de assinatura ficam fora do Git. Logs e exportações não devem vazar números, credenciais ou localização pessoal.
- Comando enviado/recebido não equivale a executado; toda confirmação deriva do resultado do dispositivo.
- Não disparar SMS, alarme prolongado ou mudanças no smartphone durante testes automatizados de desenvolvimento. Ensaios reais dependem de autorização/contato e contexto seguros.
- Usar `rg` para busca. Não desfazer alterações não relacionadas. Git com commits organizados após verificações.
- `/graphify`: ler `~/.Codex/skills/graphify/SKILL.md` antes de qualquer outra ação ao receber esse comando.

## Correção solicitada pelo proprietário — SMS simples

Decisão explícita: contatos cadastrados enviam somente STATUS, LOCALIZAR, BLOQUEAR, ESCANDALO, SILENCIO, ROUBADO ou SOS. Sem script, chave ou contador no uso comum, inclusive contatos existentes. Permissões individuais e limites permanecem. Maiúsculas/minúsculas, acentos e espaços externos são normalizados; números brasileiros são comparados integralmente com DDD. VINGANCA e PARAR não são aceitos em SMS simples. S1 assinado permanece como opção avançada. O proprietário priorizou usabilidade emergencial: SMS simples confia no número e perde autenticação criptográfica e proteção contra replay do protocolo S1; falsificação de remetente, SIM swap e comandos atrasados são limitações reais. Esta decisão substitui as instruções anteriores que exigiam assinatura para todos os SMS. Nenhum envio real de teste foi feito pelo agente.
