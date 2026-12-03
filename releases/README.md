# SENTINELA 0.1.0 experimental

- `sentinela-0.1.0-personal.apk`: release assinado para instalação pessoal. Preferir no primeiro ensaio físico.
- `sentinela-0.1.0-debug.apk`: desenvolvimento/testes; certificado diferente do pessoal.
- `SHA256SUMS-android.txt`: integridade dos APKs entregues.
- Firmware compilado e instruções de gravação em `../firmware/dist/`.

Build e assinatura verificados; instalação/funcionamento no POCO e ESP32 **não testados**. Não depender desta versão para segurança pessoal sem executar o plano de testes.

Build: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Build-Android.ps1 -Release` na raiz. ExecutionPolicy afeta apenas esse processo. Não exige Android Studio nem altera o SDK Unity original. Requer internet para dependências ausentes.

Chave e senha DPAPI ficam fora do Git em `%LOCALAPPDATA%\Sentinela\signing\`. Faça backup privado da chave **e da senha recuperável**: copiar somente o XML DPAPI para outro usuário/PC não recupera a senha. Nunca publicar esses arquivos.

Debug e pessoal não se atualizam entre si por adb install -r: certificados diferentes. Não desinstalar automaticamente; desinstalação apaga banco, chaves e configurações. Exporte evidências e reprovisione os canais se decidir trocar. Atualizações pessoais precisam da mesma chave preservada.

Binários locais são ignorados pelo Git; fontes, build e checksums são versionados. Leia os manuais e `docs/IMPLEMENTATION_STATUS.md` antes de instalar.

`SENTINELA-0.1.0-experimental.zip` reúne fontes versionadas, APKs, firmware, manuais e validation.json, sem ferramentas instaladas, caches ou segredos. Para regenerar após build/testes: `python scripts/package_release.py`. O empacotador verifica testes Android existentes, executa os testes backend e verifica o ZIP; checksum externo em SHA256SUMS-package.txt.
