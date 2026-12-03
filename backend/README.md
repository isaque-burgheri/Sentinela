# Backend pessoal e painel SENTINELA

Implementação executável em Python 3.12 ou superior, sem dependências externas. SQLite guarda eventos, última telemetria, histórico de localização, contatos e fila de comandos. O painel em `../web` usa a mesma origem, sem bibliotecas ou serviços de mapas carregados automaticamente.

## Inicialização

Na raiz do repositório:

```powershell
python -m backend.server init
python -m backend.server serve
```

Abra `http://127.0.0.1:8765` **somente para desenvolvimento local**. Usuário inicial: `proprietario`; senha escolhida interativamente, com pelo menos 14 caracteres. Para automação, `init --password-env NOME_DA_VARIAVEL` lê a senha da variável indicada. Não passe senha em argumento de linha de comando.

`init` imprime um token de dispositivo de 256 bits e dez códigos de recuperação de uso único de 80 bits. Guarde-os em gerenciador de senhas e/ou cópia física segura. Eles não são recuperáveis do banco. Não salve o resultado em um arquivo do repositório. Configure o token de dispositivo no aplicativo Android. Não use a senha do proprietário como token.

O banco padrão fica em `%LOCALAPPDATA%\Sentinela\server.sqlite3` no Windows e `~/.local/share/Sentinela/server.sqlite3` nos demais sistemas. Um caminho diferente pode ser passado com `--db` **em todas as operações**. `init` recusa sobrescrever credenciais existentes. O banco contém dados sensíveis de localização e números de telefone; use uma conta de SO individual, disco criptografado e backups protegidos. O backend não implementa criptografia do SQLite. Não exponha o arquivo em compartilhamentos de rede.

## HTTPS e acesso pela internet

O servidor recusa escutar fora de loopback. Para acesso remoto, instale um proxy HTTPS confiável na mesma máquina ou hospede o conjunto em uma VM. Domínio, credenciais do provedor e disponibilidade da máquina são necessários. Não houve publicação em infraestrutura externa durante o desenvolvimento.

Exemplo com Caddy e um domínio sob seu controle:

```powershell
python -m backend.server serve --public-origin https://sentinela.example.com
caddy run --config backend/Caddyfile.example --adapter caddyfile
```

Troque o domínio em ambos. A configuração de exemplo exige DNS e acesso do Caddy às portas apropriadas para obtenção do certificado; nenhuma porta é aberta no smartphone. O telefone só faz requisições HTTPS de saída. Como alternativa, use um túnel HTTPS autenticado e um endereço estável disponibilizado pelo provedor. Custos e planos gratuitos variam; esta versão não depende de um plano comercial específico e não promete hospedagem gratuita permanente.

`--public-origin` deve corresponder exatamente à origem HTTPS no navegador. O proxy deve preservar o cabeçalho `Host` e encaminhar apenas para `127.0.0.1:8765`. O backend não confia em `X-Forwarded-For`; todos os acessos via proxy compartilham o limitador de cinco tentativas de autenticação por cinco minutos. Ajustar esse comportamento exige configurar explicitamente a fronteira de confiança do proxy. Não use `--public-origin` para afirmar que uma conexão HTTP externa está protegida.

O cookie remoto usa `Secure`, `HttpOnly` e `SameSite=Strict`; a sessão expira em uma hora e mutações exigem token CSRF. `Host` e `Origin` são verificados. Não há CORS. Relatórios e páginas usam `Cache-Control: no-store`. A CSP impede scripts inline e enquadramento por outras páginas. Em computadores compartilhados, encerre a sessão. Não há autenticação de vários usuários nesta versão: existe uma única conta do proprietário.

O servidor stdlib é para uso pessoal com baixa concorrência, protegido por proxy. Não equivale a um serviço de produção multiusuário com mitigação de DDoS. Faça backup do banco e mantenha Python, proxy e SO atualizados.

## Contrato Android

Todas as datas são segundos Unix UTC, inclusive o horário original da localização. O Android deve verificar o certificado HTTPS normalmente; nunca instalar um verificador que aceite qualquer certificado.

`POST /api/device/sync`:

```http
Authorization: Bearer <token-do-dispositivo>
Content-Type: application/json
```

```json
{
  "state": "PROTEGIDO",
  "battery": 81,
  "connectivity": "wifi",
  "location": {
    "latitude": -23.55,
    "longitude": -46.63,
    "accuracy": 18.0,
    "timestamp": 1796200000
  },
  "events": [
    {"id": "id-local-estavel", "kind": "ble_lost", "detail": "heartbeat ausente", "timestamp": 1796200000}
  ],
  "acks": []
}
```

`location` pode ser `null`; o backend preserva a última leitura, **sem atualizar seu horário**. Sem localização anterior, permanece indisponível. Coordenadas, precisão, bateria, tamanho de campos e datas futuras são validados. Eventos com o mesmo `id` são deduplicados. No máximo 100 eventos e 40 confirmações por requisição; corpo limitado a 128 KiB.

Resposta:

```json
{
  "commands": [
    {
      "id": "identificador-aleatorio-do-comando",
      "command": "BLOQUEAR",
      "expires_at": 1796200120,
      "owner_confirmed": false,
      "status": "pending"
    }
  ],
  "server_time": 1796200000
}
```

O aplicativo faz polling; não há push FCM nesta versão. Sugestão inicial: 15–60 segundos durante protocolo ativo, ajustando consumo e restrições reais do Android. A fila nunca indica execução por simples entrega HTTP. Antes de agir, o Android deve:

1. Verificar expiração usando horário confiável e registrar o ID persistentemente contra execução duplicada.
2. Enviar `acks: [{"id":"…","status":"received"}]` em um sync e aguardar resposta do servidor.
3. Executar uma única vez, se ainda válido e autorizado pelas regras locais.
4. Enviar `acks: [{"id":"…","status":"executed","detail":"resultado real"}]` ou `status:"failed"`.

`executed` ou `failed` antes de `received` recebe HTTP 409. Repetir a mesma confirmação é idempotente; regredir estado é recusado. Syncs são transacionais: um lote inválido é revertido. Em falha de rede, o aparelho deve manter confirmações em outbox e reenviar; o servidor pode repetir comandos pendentes e recebidos, por isso a deduplicação no aparelho é obrigatória. Se uma confirmação atravessar o prazo de expiração durante o transporte, o sync retorna 200 com `rejected_acks: [{"id":"…","status":"expired"}]`, registra a confirmação tardia e mantém o comando `expired`. Isso permite consumir a outbox sem travar sincronizações futuras; não confirma execução dentro do prazo. O Android deve executar após recebimento apenas os comandos ainda presentes na resposta com `status:"received"`, verificar o `server_time` e registrar o resultado tardio em eventos quando necessário.

TTL padrão 120 segundos; intervalo permitido 15–300 segundos, até 20 comandos simultâneos na fila. Comandos `received` também expiram. A interface distingue pendente, recebido, execução confirmada, falha e expirado. Falha do backend não altera automaticamente o estado de proteção no telefone.

`VINGANCA` só retorna `owner_confirmed:true` após autenticação reforçada no backend; o Android deve rejeitar esse comando sem esse atributo e manter as próprias condições de segurança. Nunca derive VINGANCA da perda de BLE.

Para revogar o acessório lógico do backend e emitir um novo token:

```powershell
python -m backend.server rotate-device
```

Exige a senha interativamente. O token anterior deixa de autenticar imediatamente; atualize a configuração Android. Não revoga o pareamento BLE ou contatos SMS do aplicativo.

## API do proprietário

| Método e rota | Uso |
| --- | --- |
| `POST /api/login` | `{username,password}`; retorna `{csrf}` e cookie de sessão |
| `GET /api/session` | Recupera CSRF da sessão já autenticada |
| `POST /api/logout` | Encerra sessão e desafios pendentes |
| `POST /api/recover` | `{username,code,new_password}`; consome código, troca senha e revoga todas as sessões |
| `GET /api/status` | Telemetria, últimos 100 comandos, 250 eventos, contatos e número de códigos restantes |
| `POST /api/commands` | `{command,ttl}`; somente proprietário, retorna solicitação pendente |
| `POST /api/master/prepare` | `{password}`; reautentica e retorna desafio de dois minutos, vinculado à sessão |
| `POST /api/master/confirm` | `{challenge,recovery_code,confirmation:"CONFIRMO VINGANCA"}`; consome desafio/código e enfileira VINGANCA por 60 segundos |
| `POST /api/contacts` | `{id?,name,phone,permissions}`; telefone E.164, permissões sem VINGANCA/PARAR |
| `POST /api/contacts/delete` | `{id}`; remove cadastro do painel |
| `GET /api/report` | Exporta todos os eventos/comandos em JSON, sem credenciais |

Todas as mutações autenticadas exigem `X-CSRF-Token`. Não inclua códigos permanentes em alertas SMS. Login, recuperação e ambos os passos de VINGANCA possuem limitação persistente de tentativas. O segundo fator de VINGANCA é um código offline de uso único; não depende do telefone roubado.

## Limitações explícitas

- Contatos do painel ainda não são sincronizados para o Android. O painel informa isso. Cadastre e revogue a autenticação SMS também no aplicativo; a lista web não torna um remetente autorizado no telefone.
- O painel oferece link Google Maps e mapa OpenStreetMap incorporado, carregado apenas pelo botão “Carregar mapa externo”. Ao solicitar o mapa, as coordenadas da leitura são enviadas ao OSM; ao abrir o link, são enviadas ao Google. O painel mostra precisão/horário e rotula leituras com mais de dois minutos como antigas; o mapa não obtém uma leitura nova. Não há geocodificação. [Formato oficial de incorporação OSM](https://wiki.openstreetmap.org/wiki/Export).
- Exportação JSON implementada; PDF não implementado neste componente.
- Envio alternativo de alertas pela internet, múltiplos dispositivos, renovação de códigos de recuperação e retenção automática de eventos não estão implementados. Monitore espaço do disco; não use este backend como único backup de evidências.
- Dados no servidor autenticam o canal e registram o que o aplicativo informou; um telefone comprometido pode fornecer telemetria falsa. Não há assinatura pericial, atestação de hardware ou promessa de valor probatório.
- O backend não habilita conectividade, SMS, execução em segundo plano ou privilégios no Android. Essas funções dependem das implementações e permissões do aplicativo.

## Validação

```powershell
python -m unittest discover -s tests -p backend_test.py -v
node --check web/app.js
```

Os testes automatizados cobrem autenticação, CSRF, origem/Host, recuperação, replay de confirmação, expiração, ciclo real HTTP, validação de telemetria, último local conhecido, contatos, transações e VINGANCA em duas etapas. Esses testes usam bancos temporários e segredos efêmeros. Não comprovam funcionamento no smartphone, entrega SMS, disponibilidade pública HTTPS ou segurança de um provedor externo.
