# Progresso

## Marco 1 — Estrutura do projeto

- Módulos Android e JVM criados na raiz do workspace. Manifesto, subtipos do IME e configuração de SDK definidos.
- Preparação do Gradle Wrapper, Android SDK 35 e corpus dos dicionários iniciada.

## Marco 2 — Núcleo e dicionários

- Camadas PT/EN, estados de Shift, política do editor e reconhecimento de gestos implementados no módulo JVM.
- Trie, distância ponderada pelo layout, previsão contextual e dicionários base compactados incluídos.

## Marco 3 — Integração Android e ferramentas de distribuição

- Serviço IME, editor, gestos com prévia, barra de utilidades, busca de emojis e configuração Android integrados.
- README, script de instalação PowerShell e testes unitários incluídos. Build e testes em execução com JDK 17.

## Marco 4 — Build e recriação local

- `assembleDebug` e `testDebugUnitTest` concluídos, com 17 testes verdes.
- APK de aproximadamente 1,09 MiB gerado. A inspeção do manifesto empacotado confirmou `minSdk 26`, `targetSdk 35` e apenas a permissão de vibração.
- Extrator Python autossuficiente criado na raiz. Uma cópia extraída do zero também compilou e passou nos testes.

## Marco 5 — Verificação de compatibilidade e privacidade

- `lintDebug` passou sem apontamentos. As chamadas de API 31+ têm fallback para versões anteriores.
- Preferências privadas excluídas também do backup e da transferência de dados nas regras do Android 12+.

## Marco 6 — Integração no Android 15

- APK instalado e IME ativado e selecionado por ADB. O teclado apareceu em um editor de outro aplicativo, inseriu `ç`, apagou o caractere e entregou a ação de pesquisa.
- Corrigido o empacotamento dos dicionários para manter os nomes e os bytes lidos pelo IME. Incluídos dois testes sobre os dicionários distribuídos.
- Ajustado o espaço inferior do painel quando a barra de navegação do Android se sobrepõe à última linha.
- A versão final passou no build, nos 19 testes e no lint. O extrator final recriou 47 arquivos e a cópia compilou e passou nos mesmos testes.
