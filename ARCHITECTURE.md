# Arquitetura

## Marco 1 — Limites dos módulos

- `app` contém o serviço Android, a tela de configuração, as Views e os adaptadores do sistema.
- `core` é Kotlin/JVM puro e contém as regras de entrada, os layouts, os gestos e a previsão.
- O aplicativo declara apenas a permissão de vibração e usa a biblioteca padrão do Kotlin em produção.

## Marco 2 — Motor Kotlin/JVM

- `KeyboardLayout` produz linhas ponderadas e alternativas de pressão longa. `EditorPolicy` interpreta os campos públicos de `EditorInfo` e `InputType`.
- `ShiftState`, `DoubleSpace`, `HorizontalGesture` e `WordDeletion` isolam estados e limiares de interação.
- `WordTrie` usa vetores primitivos para filhos, irmãos, terminais e quatro candidatos por prefixo. A correção usa distância de edição com transposição e custo menor para teclas vizinhas ou variantes acentuadas.
- O dicionário empacotado usa TSV em gzip. Uma tabela contextual por idioma prioriza palavras seguintes.

## Marco 3 — Integração com Android

- `KeyboardService` interpreta o campo atual e coordena preferências, painel, editor, dicionário e área de transferência.
- `KeyboardPanel` usa Views nativas, com reconhecimento de toque por tecla, pressão longa, repetição de Backspace e popups ancorados. A busca de emoji usa o próprio teclado e mantém o termo no IME.
- `EditorSession` agrupa substituições em edição em lote, usa `InputConnection` para texto e seleção, e envia eventos DPAD para mover o cursor. O deslize de Backspace seleciona temporariamente o trecho quando o editor oferece posição absoluta e sempre pode exibir o texto selecionado na faixa.
- `LocalPrediction` carrega e consulta dicionários em uma fila de trabalho. Um identificador de geração evita aplicar resultados de campos ou idiomas anteriores. Palavras aprendidas são limitadas a 300 por idioma e ficam em preferências privadas.
- `ClipboardHistory` guarda até 20 trechos em memória e limita a 10 itens fixados. O IME ignora clipes sensíveis e interrompe a leitura em campos de senha e enquanto o painel estiver oculto.
- `SettingsActivity` apresenta as duas etapas do assistente, um campo de teste e as preferências visuais e de entrada.

## Marco 4 — Empacotamento e portabilidade

- O Wrapper inclui o JAR oficial e verifica o SHA-256 da distribuição Gradle. O APK usa um ícone vetorial XML e inclui atribuição do corpus.
- `extract_android_keyboard.py` carrega um ZIP embutido, verifica sua integridade, valida os caminhos e recria o projeto com o Wrapper e o próprio extrator. A segunda execução reaproveita arquivos idênticos.
- `install_debug.ps1` compila com `gradlew.bat` e instala o APK por ADB, com seleção de número de série opcional.

## Marco 5 — Compatibilidade e persistência

- O acesso a `SurroundingText` fica atrás da verificação de API 31. Nas versões anteriores o editor lê o texto anterior e a seleção pelas chamadas compatíveis.
- As preferências do teclado e palavras aprendidas ficam fora de backup em nuvem e transferência de aparelho. Apagar o aprendizado invalida gravações que já estavam na fila.

## Marco 6 — Recursos selecionados no APK

- `EmbeddedDictionary` recebe os fluxos de entrada e lê TSV em gzip sob a extensão `.dict`. O Android preserva o nome e os bytes do arquivo, e os testes usam o mesmo leitor do serviço.
- O painel compara a área que ocupa na tela com a barra de navegação do sistema e reserva espaço quando há sobreposição.
- Os assets verificados no APK alimentam o mesmo leitor nas duas variantes de idioma. O extrator inclui o código, recursos, testes e Wrapper usados no build final.
