package pt.lumin.launcher

import java.util.Calendar

/** Datas e textos do Modo Natal. */
object Festive {
    fun isSeason(now: Calendar = Calendar.getInstance()): Boolean {
        val m = now.get(Calendar.MONTH); val d = now.get(Calendar.DAY_OF_MONTH)
        return m == Calendar.DECEMBER || (m == Calendar.JANUARY && d <= 6)
    }

    /** Dias até 25 de dezembro (0 no dia de Natal, -1 depois). */
    fun daysToChristmas(now: Calendar = Calendar.getInstance()): Int {
        if (now.get(Calendar.MONTH) != Calendar.DECEMBER) return if (now.get(Calendar.MONTH) == Calendar.JANUARY) -1 else 99
        return (25 - now.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(if (now.get(Calendar.DAY_OF_MONTH) > 25) -1 else 0)
            .let { if (now.get(Calendar.DAY_OF_MONTH) > 25) -1 else it }
    }

    fun headline(now: Calendar = Calendar.getInstance()): String {
        val d = daysToChristmas(now)
        val m = now.get(Calendar.MONTH); val day = now.get(Calendar.DAY_OF_MONTH)
        return when {
            m == Calendar.DECEMBER && day == 24 -> "Hoje é Consoada 🕯️ Bom bacalhau!"
            d == 0 -> "Feliz Natal! 🎄"
            d == 1 -> "Amanhã é Natal! 🎁"
            d in 2..30 -> "Faltam $d dias para o Natal 🎄"
            m == Calendar.DECEMBER && day == 31 -> "Bom Ano Novo! 🥂"
            m == Calendar.JANUARY && day == 1 -> "Feliz Ano Novo! 🎆"
            m == Calendar.JANUARY && day == 6 -> "Dia de Reis 👑 Bolo-rei à mesa!"
            else -> "Boas Festas! ✨"
        }
    }

    /** Ideias rápidas para o chat em modo Natal. */
    val ideas = listOf(
        "Cria um postal de Natal para a minha família",
        "Gera uma imagem do Porto com neve no Natal",
        "Desenha o Pai Natal a surfar na Nazaré",
        "Ideias de prendas até 20€",
        "Ementa para a Consoada",
        "Escreve uma mensagem de Boas Festas para clientes",
    )
}
