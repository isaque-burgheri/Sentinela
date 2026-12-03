# Artefatos experimentais ESP32-C3

Compilados a partir de `firmware/src/main.cpp` com o perfil `sentinela-c3` em
`platformio.ini`. Checksums SHA-256 em `SHA256SUMS`; não contêm segredo provisionado.
Não são assinados criptograficamente nem validados em dispositivo físico.

Usar `python -m platformio run --target upload --upload-port <porta identificada>`
na pasta firmware para gravação; ele seleciona offsets e imagem auxiliar corretos.
Não gravar firmware.bin no endereço 0; ele não é uma imagem de flash completa.
O primeiro upload deve ocorrer sem bateria ligada ao circuito e com alimentação
USB isolada conforme `hardware/README.md`. Provisionar chave pessoal depois.
