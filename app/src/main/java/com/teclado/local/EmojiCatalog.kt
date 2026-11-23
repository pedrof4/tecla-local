package com.teclado.local

import com.teclado.local.core.SearchText

internal data class Emoji(val glyph: String, val keywords: String)

internal object EmojiCatalog {
    val categories = linkedMapOf(
        R.string.emoji_faces to """
            😀 feliz sorriso smile happy
            😃 alegre feliz grin
            😄 feliz sorrindo smile happy
            😁 dente sorriso grin
            😂 rir lágrimas laughter tears
            🤣 gargalhada rolando laugh rofl
            🙂 sorriso smile
            😉 piscar wink
            😍 paixão amor olhos heart love
            🥰 amor apaixonado love hearts
            😎 legal óculos cool glasses
            🤔 pensando dúvida thinking
            😢 triste choro sad cry
            😭 chorar lágrimas crying sad
            😡 bravo raiva angry
            😴 sono dormir sleep
            😮 surpresa boca surprised
            😬 tenso nervoso grimace
            😅 nervoso suor sweat smile
            🥳 festa aniversário party birthday
            🤩 estrela incrível star eyes
            😇 anjo angel halo
        """,
        R.string.emoji_people to """
            👍 positivo joia thumbs up like
            👎 negativo ruim thumbs down dislike
            👋 oi tchau onda wave hello
            🙌 mãos comemoração hands celebrate
            👏 palmas aplauso clap
            🙏 por favor rezar oração pray thanks
            ✌️ paz vitória peace victory
            🤝 acordo aperto handshake
            💪 força músculo strong flex
            👀 olhos olhar eyes look
            🤞 sorte dedos fingers crossed
            🤟 amor gesto love hand
            🫶 coração mãos heart hands
            💃 dança mulher dance
            🏃 correr corrida runner running
        """,
        R.string.emoji_nature to """
            🐶 cachorro cão dog
            🐱 gato cat
            🐻 urso bear
            🦊 raposa fox
            🦋 borboleta butterfly
            🐝 abelha bee
            🌻 girassol flor sunflower flower
            🌹 rosa flor rose flower
            🌱 planta broto seedling plant
            🌵 cacto cactus
            🌲 árvore tree
            ☀️ sol dia sun
            🌙 lua noite moon
            🌈 arco íris rainbow
            🌧️ chuva rain
            ❄️ neve frio snow
            🔥 fogo fire
            🌊 onda mar wave ocean
        """,
        R.string.emoji_food to """
            🍎 maçã fruta apple
            🍌 banana fruta fruit
            🍓 morango strawberry
            🍉 melancia watermelon
            🍇 uva grape
            🥑 abacate avocado
            🍕 pizza comida food
            🍔 hambúrguer burger food
            🍟 batata frita fries
            🍣 sushi comida food
            🎂 bolo aniversário cake birthday
            🍫 chocolate doce candy
            🍦 sorvete ice cream
            ☕ café coffee
            🍵 chá tea
            🥤 bebida copo drink
            🍺 cerveja beer
        """,
        R.string.emoji_objects to """
            🎉 festa confete party celebration
            🎁 presente gift
            🎈 balão balloon
            📷 câmera foto camera photo
            💻 computador laptop
            📱 celular telefone phone
            📚 livro books
            ✏️ lápis pencil
            💡 luz ideia light idea
            🔒 cadeado bloqueado lock
            🔑 chave key
            🎵 música nota music note
            ⚽ bola futebol soccer
            🏆 troféu vitória trophy
            🚗 carro car
            ✈️ avião viagem plane travel
            ⏰ relógio hora alarm clock
            📍 localização pino pin location
        """,
        R.string.emoji_symbols to """
            ❤️ coração amor red heart love
            🧡 coração laranja orange heart
            💛 coração amarelo yellow heart
            💚 coração verde green heart
            💙 coração azul blue heart
            💜 coração roxo purple heart
            🖤 coração preto black heart
            💔 coração partido broken heart
            ✨ brilho sparkles
            ⭐ estrela star
            ✅ certo feito check done
            ❌ erro cancelar cross wrong
            ⚠️ aviso alerta warning
            💯 cem perfeito hundred
            ♻️ reciclar reciclagem recycle
            🇧🇷 brasil bandeira brazil flag
            🇺🇸 estados unidos bandeira english us flag
            🇵🇹 portugal bandeira flag
        """
    ).mapValues { (_, text) ->
        text.trimIndent().lineSequence().map { Emoji(it.substringBefore(' '), it.substringAfter(' ')) }.toList()
    }
    private val searchable = categories.values.flatten().associateWith { SearchText.fold(it.keywords) }

    fun search(query: String): List<Emoji> {
        val terms = SearchText.fold(query).trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        return searchable.filter { (_, keywords) -> terms.all(keywords::contains) }.keys.toList()
    }
}
