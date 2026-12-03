# Recuperar a assinatura em outro Windows

`signing-backup.enc`, quando criado, contém a chave pessoal e a senha original cifradas com AES-256-GCM. A senha de recuperação é escolhida pelo proprietário e não fica no repositório. Scrypt: N=131072, r=8, p=1, salt aleatório de 16 bytes; nonce GCM de 12 bytes e cabeçalho autenticado. Sem a senha de recuperação não é possível restaurar.

Guarde essa senha num gerenciador de senhas ou cópia offline independente deste PC. Se alguém obtiver o arquivo, poderá tentar adivinhar a senha: use senha longa, única e imprevisível.

No novo Windows, instale Python e execute na raiz:

```powershell
python -m pip install cryptography
python scripts/signing_backup.py restore --gui --output "$env:LOCALAPPDATA\Sentinela\signing"
```

O destino não pode existir nem ficar dentro do repositório. O script recupera a mesma chave e recria credential.xml com DPAPI do NOVO usuário Windows. Não precisa do perfil Windows antigo. Depois configure JDK/SDK conforme docs/INSTALLATION.md e use scripts/Build-Android.ps1 -Release.

Teste sem dados reais: `python scripts/signing_backup.py self-test`.
Criar backup: `python scripts/signing_backup.py create --gui`.
Nunca publique a chave restaurada, credential.xml ou a senha de recuperação.
