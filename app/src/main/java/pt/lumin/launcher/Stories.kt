package pt.lumin.launcher

import kotlin.random.Random

/** Uma página da história: texto narrado + descrição da ilustração (em inglês, para a IA de imagem). */
data class StoryPage(val text: String, val scene: String, val image: String? = null)

data class Story(val title: String, val pages: List<StoryPage>, val style: String)

/**
 * Histórias de Natal: o cérebro local escreve a história (se estiver ativo); senão um gerador
 * com milhares de combinações monta uma história diferente de cada vez.
 */
object Stories {
    val THEMES = listOf("Pai Natal", "Renas mágicas", "Duendes da fábrica", "Neve no Porto", "Presépio", "Boneco de neve", "Estrela perdida", "Comboio de Natal")
    val STYLES = listOf(
        "Desenho animado 3D" to "3d animated movie still, pixar style, soft cinematic light, cute characters, vibrant",
        "Aguarela" to "children's book watercolor illustration, soft pastel, hand painted, warm",
        "Anime" to "anime movie still, studio ghibli inspired, detailed background, warm light",
        "Livro clássico" to "classic storybook illustration, gouache, vintage christmas card style",
    )

    /** Pede ao cérebro local: 5 cenas no formato "CENA: texto | IMAGEM: descrição em inglês". */
    fun prompt(hero: String, theme: String, extra: String): String =
        "Escreve uma história de Natal curta para crianças, em português de Portugal, com 5 cenas. " +
            "O herói chama-se $hero e o tema é «$theme». ${if (extra.isNotBlank()) "Detalhe: $extra. " else ""}" +
            "Cada cena tem 2 ou 3 frases simples, mágicas e com final feliz. " +
            "Responde APENAS com 5 linhas, cada uma assim:\n" +
            "CENA: <texto da cena em português> | IMAGEM: <descrição curta da imagem em inglês>\n" +
            "Primeiro escreve uma linha TÍTULO: <título>."

    fun parse(raw: String, hero: String, theme: String, style: String): Story? {
        val title = Regex("(?im)^\\s*T[IÍ]TULO\\s*:\\s*(.+)$").find(raw)?.groupValues?.get(1)?.trim()?.trim('*', '"')
        val pages = Regex("(?im)^\\s*\\**\\s*CENA[^:]*:\\s*(.+?)\\s*\\|\\s*IMAGEM\\s*:\\s*(.+)$").findAll(raw).map {
            StoryPage(it.groupValues[1].trim().trim('*'), it.groupValues[2].trim().trim('*'))
        }.toList()
        if (pages.size < 3) return null
        return Story(title ?: "$hero e o Natal mágico", pages.take(6), style)
    }

    // ---------- Gerador sem IA (milhares de variações) ----------

    private val places = listOf(
        "numa aldeia coberta de neve" to "snowy village with warm lights",
        "na Ribeira do Porto iluminada" to "Porto riverside at night with christmas lights and snow",
        "no Polo Norte" to "north pole with aurora borealis",
        "numa floresta de pinheiros" to "pine forest with snow and fireflies",
        "numa casa quentinha junto à lareira" to "cozy living room with fireplace and christmas tree",
        "num castelo de gelo" to "ice castle sparkling under the moon",
    )
    private val friends = listOf(
        "uma rena chamada Faísca" to "a small reindeer with a glowing red nose",
        "um duende trapalhão chamado Pimpão" to "a funny little elf with a green hat",
        "um boneco de neve falante" to "a friendly talking snowman",
        "um pinguim curioso" to "a curious little penguin with a scarf",
        "uma estrela cadente" to "a shining shooting star with a face",
        "um gato com gorro de Natal" to "a cat wearing a santa hat",
    )
    private val problems = listOf(
        "o trenó do Pai Natal avariou" to "santa's sleigh broken in the snow",
        "os presentes desapareceram todos" to "empty sack, missing presents",
        "a estrela da árvore perdeu o brilho" to "christmas tree star without light",
        "uma tempestade de neve tapou o caminho" to "heavy snow storm blocking the path",
        "o Pai Natal ficou constipado" to "santa claus in bed with a cold, tea and blanket",
    )
    private val solutions = listOf(
        "juntaram todos os amigos da aldeia" to "many friends working together, teamwork",
        "usaram um mapa mágico feito de luzes" to "glowing magical map floating in the air",
        "cantaram uma canção que acendeu a noite" to "characters singing, golden light sparkles everywhere",
        "partilharam o que tinham com quem precisava" to "giving gifts to a happy family",
    )

    fun offline(hero: String, theme: String, styleIdx: Int, seed: Long = System.nanoTime()): Story {
        val r = Random(seed)
        val (pl, plE) = places.random(r)
        val (fr, frE) = friends.random(r)
        val (pb, pbE) = problems.random(r)
        val (so, soE) = solutions.random(r)
        val h = hero.ifBlank { "Tomás" }
        val pages = listOf(
            StoryPage("Era uma vez $h, que vivia $pl. Faltavam poucos dias para o Natal e tudo brilhava com $theme no pensamento.", "a happy child named $h, $plE, christmas eve"),
            StoryPage("Numa noite fria, $h encontrou $fr, que lhe contou um segredo: $pb!", "$h meeting $frE, surprised faces, $plE"),
            StoryPage("Sem o Natal, as crianças do mundo ficariam tristes. $h respirou fundo e disse: «Nós vamos resolver isto!»", "$h and $frE looking determined, $pbE"),
            StoryPage("Para isso, $so. Foi a noite mais mágica de sempre.", "$soE, $plE, magical christmas night"),
            StoryPage("Na manhã de Natal, todos sorriam. $h aprendeu que o melhor presente é estarmos juntos. Fim. 🎄", "$h celebrating christmas morning with family and $frE, presents, joy"),
        )
        return Story("$h e o Natal mágico", pages, STYLES[styleIdx].first)
    }
}
