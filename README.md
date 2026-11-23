# Tecla Local

Teclado Android offline em Kotlin, com português do Brasil (ABNT2/QWERTY) e inglês dos EUA (QWERTY). Compatível com Android 8.0 (API 26) ou posterior. O pacote tem como alvo Android 15 (API 35).

## Compilar e instalar

Use um JDK 17 ou posterior, com o SDK Android Platform 35, Build Tools 35.0.0 e Platform-Tools. Defina `ANDROID_HOME` para o SDK ou abra a raiz no Android Studio para gerar `local.properties`. O Gradle Wrapper 8.10.2, inclusive o JAR, já acompanha o projeto. A primeira compilação baixa as ferramentas e as dependências de build. O aplicativo funciona offline.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

No Windows, execute os comandos no PowerShell na raiz do projeto com um dispositivo autorizado em `adb devices`.

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\install_debug.ps1
# Para escolher entre vários dispositivos:
# .\install_debug.ps1 -Serial emulator-5554
```

Abra **Tecla Local**. Siga os passos **Ativar Tecla Local** nas configurações do Android e **Selecionar como teclado** no seletor do sistema. Use o campo de teste para digitar.

```bash
# Opcional: ative e selecione o IME diretamente pelo terminal após a instalação.
# adb shell ime enable com.teclado.local/.KeyboardService
# adb shell ime set com.teclado.local/.KeyboardService
```

## Digitação e atalhos

| Ação | Como usar |
| --- | --- |
| Alternar português e inglês | Toque em **◎** ou segure a barra de espaço. |
| Inserir acentos | Segure uma letra e toque em uma alternativa ou deslize até ela. O layout PT também tem a tecla **Ç**. |
| Shift e Caps Lock | Toque em Shift para uma maiúscula. Toque duas vezes ou segure para fixar. |
| Números e símbolos | Toque em **?123** e depois em `=\<`. Campos numéricos e telefônicos abrem layouts próprios. |
| Emojis | Toque em **☺**, navegue pelas categorias ou toque em **Buscar emoji** e digite um termo em português ou inglês. |
| Mover cursor | Deslize para qualquer lado na barra de espaço. |
| Apagar palavras | Deslize para a esquerda a partir de **⌫**. O texto marcado é apagado ao soltar. Volte à origem para cancelar. |
| Pontuar | Toque duas vezes rapidamente em espaço depois de uma palavra. |
| Alternar a faixa superior | Toque no ícone à esquerda da faixa para alternar sugestões, área de transferência e atalhos. |
| Fixar e limpar histórico | Segure um item para fixar ou desafixar. Deslize a faixa até **Limpar** para esvaziar o histórico do IME. |
| Desfazer | Use **↶** na faixa de atalhos para reverter a última edição do IME quando o texto ao redor do cursor ainda corresponder. |

O histórico em memória aceita até 20 textos, com até 10 itens fixos. Reiniciar o processo do teclado limpa todos os itens. Clipes marcados como sensíveis pelo Android ficam fora do histórico. Campos de senha desativam sugestões, correção, aprendizado, emojis, histórico e prévias de teclas e deleção. O aprendizado é opcional, vem desligado e pode ser apagado nas configurações.

## Recriar o projeto em outro computador

Copie somente `extract_android_keyboard.py` e execute com Python 3.8 ou posterior. A extração usa a biblioteca padrão e funciona offline.

```powershell
python .\extract_android_keyboard.py
cd .\android-keyboard
.\gradlew.bat assembleDebug
```

O script cria `android-keyboard/` no diretório corrente. Arquivos idênticos podem ser extraídos novamente. Se já existir um arquivo diferente no destino, o comando informa o conflito.

Consulte [ARCHITECTURE.md](ARCHITECTURE.md), [TEST_REPORT.md](TEST_REPORT.md) e [DICTIONARIES.md](DICTIONARIES.md) para verificar a implementação, os testes e a origem dos dados.
