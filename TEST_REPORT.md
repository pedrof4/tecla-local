# Relatório de testes

## Marco 1 — Ambiente

- OpenJDK 21 disponível. SDK Android ausente na inspeção inicial. Instalação local das ferramentas Android iniciada em `work/sdk`.
- Build, testes e inspeção de permissões aguardam a implementação.

## Marco 2 — Ferramentas e dados

- Plataforma Android 35, Build Tools 35.0.0 e Gradle Wrapper 8.10.2 instalados no workspace.
- O download do Gradle por Java usa o proxy do ambiente. A configuração do projeto permanece portátil.
- Geração do corpus concluída. Os dois arquivos gzip totalizam 140.287 bytes.
- Preparação de um AVD AOSP API 35 iniciada para verificar a integração com o Android.

## Marco 3 — Primeira compilação e casos automatizados

- O runtime Java do ambiente não incluía `javac`. Um JDK 17 foi preparado em `work/jdk17` e usa o repositório de certificados do sistema para acessar o proxy durante a compilação.
- Os testes passam pelas regras JVM e pelos valores públicos de `InputType` e `EditorInfo` do Android. A verificação de execução usa um emulador separado.

## Marco 4 — Build Android e reconstrução

| Verificação | Resultado |
| --- | --- |
| `./gradlew assembleDebug` | Passou com JDK 17, plataforma Android 35, Build Tools 35.0.0, AGP 8.8.2 e Gradle 8.10.2. |
| `./gradlew testDebugUnitTest` | 17 testes passaram, sendo 13 no núcleo JVM e 4 de mapeamento Android. |
| `aapt dump badging` e `aapt dump permissions` | IME presente, API mínima 26, alvo 35, somente `android.permission.VIBRATE`. |
| `apksigner verify` | Assinatura de depuração válida. |
| Recriação do projeto | Execução em diretório vazio, reexecução idempotente, JAR idêntico, build e testes aprovados na cópia. |

O APK foi gerado em `app/build/outputs/apk/debug/app-debug.apk` (1.142.513 bytes neste marco).

## Marco 5 — Análise estática

- `./gradlew lintDebug` passou sem apontamentos, incluindo verificação de APIs no `minSdk 26`.
- Build e 17 testes executados novamente após os ajustes de compatibilidade. APK desta rodada com 1.143.682 bytes.

## Marco 6 — APK final e execução em API 35

- 19 testes passaram. Os dois novos casos carregam os dicionários que acompanham o app e verificam autocomplete, autocorreção e palavra seguinte nos dois idiomas.
- O ZIP do APK contém `assets/words-pt.dict` e `assets/words-en.dict` com bytes iguais aos da origem e 12.002 e 12.004 entradas, respectivamente. O manifesto empacotado segue com apenas a permissão de vibração. A assinatura de debug foi verificada novamente.
- APK final com 1.134.260 bytes. Instalação, registro, habilitação e seleção do IME foram exercitados no emulador AOSP API 35.
- Um editor de teste externo recebeu o caractere `ç`, a tecla Backspace removeu o caractere e a tecla de ação despachou `IME_ACTION_SEARCH`.
- O emulador usou CPU emulada por software, com reinicialização do serviço de sistema e atrasos de interface durante os testes. Latência física e execução do script PowerShell em Windows ficaram fora da validação disponível neste ambiente Linux.
- A versão final passou novamente em `assembleDebug`, `testDebugUnitTest` e `lintDebug`. Os 47 arquivos do projeto recriado coincidiram com a origem. A cópia extraída compilou em modo offline com as dependências já em cache, e seus 19 testes passaram.
- O extrator foi testado em um destino vazio, na reexecução e com um arquivo conflitante. A última situação preservou o arquivo que já existia.
- A sessão interativa confirmou digitação e ação de editor. Os caminhos de gestos, Shift/Caps Lock e política de senha têm cobertura automatizada, e a revisão visual do último ajuste de navegação ficou limitada pela instabilidade do emulador.
