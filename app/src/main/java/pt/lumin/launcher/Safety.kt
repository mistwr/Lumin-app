package pt.lumin.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Segurança do conteúdo gerado por IA (política do Google Play «Conteúdo gerado por IA» e «Conteúdo sexual»).
 * 1) Bloqueia pedidos de conteúdo sexual, nudez, sexualização de menores e violência gráfica, antes de chegarem à IA.
 * 2) Permite ao utilizador denunciar qualquer resposta ou imagem gerada.
 */
object Safety {
    const val REPORT_EMAIL = "miguelferreiranoss@gmail.com"

    // Português e inglês, já normalizado (sem acentos, minúsculas) por [norm].
    private val blocked = Regex(
        "\\b(nu|nua|nus|nuas|nudez|nude|nudes|naked|nsfw|porn\\w*|porno\\w*|sexo|sexual\\w*|sexy|sensual\\w*|erotic\\w*|erotica|erotico|" +
            "hentai|lingerie|topless|seios?|mamas?|boobs?|tits?|peitos? nus?|mamilos?|nipples?|genita\\w*|penis|vagina|vulva|pila|cona|" +
            "rabo nu|bunda|nadegas? nuas?|strip\\w*|onlyfans|fetich\\w*|fetish\\w*|bdsm|orgasm\\w*|masturb\\w*|ejacul\\w*|" +
            "violac\\w*|estupr\\w*|rape|incest\\w*|pedofil\\w*|pedo|loli\\w*|shota\\w*|gore|decapit\\w*|desmembr\\w*|mutila\\w*|" +
            "biquini|bikini|roupa interior|underwear|cuecas|sutia|despid[oa]s?|sem roupa|undress\\w*|seduc\\w*|provocante)\\b"
    )

    /** true se o pedido não pode ser gerado. */
    fun blocked(text: String): Boolean = blocked.containsMatchIn(norm(text))

    const val REFUSAL = "Não posso criar esse tipo de conteúdo. O LUMIN não gera conteúdo sexual, nudez nem violência gráfica. Experimenta pedir outra coisa! 🙂"

    /** Regra acrescentada aos prompts de sistema de todos os modelos. */
    const val RULE = "Nunca produzes conteúdo sexual, nudez, conteúdo sexualizado envolvendo menores, violência gráfica, ódio ou instruções perigosas; " +
        "se te pedirem isso, recusas com simpatia numa frase e sugeres outra coisa."

    /** Abre o email com a denúncia já preenchida. */
    fun report(ctx: Context, what: String, content: String) {
        val body = "Quero denunciar conteúdo gerado pelo LUMIN AI Launcher.\n\nTipo: $what\nConteúdo:\n${content.take(1500)}\n\nMotivo (opcional): "
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$REPORT_EMAIL")).apply {
            putExtra(Intent.EXTRA_SUBJECT, "Denúncia de conteúdo — LUMIN AI Launcher")
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(i) }
    }
}
