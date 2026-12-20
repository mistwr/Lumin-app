package pt.lumin.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun calc() {
        assertEquals("4", Calc.tryEval("2+2"))
        assertEquals("21", Calc.tryEval("3 x 7"))
        assertEquals("2,5", Calc.tryEval("5/2"))
        assertEquals("14", Calc.tryEval("2+3*4"))
        assertEquals("20", Calc.tryEval("(2+3)*4"))
        assertEquals("15", Calc.tryEval("150*10%"))
        assertNull(Calc.tryEval("whatsapp"))
        assertNull(Calc.tryEval("2026"))
    }
    @Test fun suggest() {
        assertEquals("poupar", Catalog.suggest("pago muito de luz")?.id)
        assertEquals("poupar", Catalog.suggest("Quero mudar de operadora, estou na MEO")?.id)
        assertEquals("ementas", Catalog.suggest("dá-me ideias para o jantar")?.id)
        assertNull(Catalog.suggest("quem és tu?"))
    }
    @Test fun versions() {
        assertTrue(ReleaseRepo.isNewer("1.6.0", "1.5.2"))
        assertTrue(!ReleaseRepo.isNewer("1.4.1.1", "1.4.1.1"))
        assertTrue(!ReleaseRepo.isNewer("0.4.0", "0.4.0-debug"))
    }

    @Test fun labels() {
        org.junit.Assert.assertEquals("LUMIN AI", shortLabel("LUMIN AI"))
        org.junit.Assert.assertEquals("Games", shortLabel("LUMIN AI GAMES"))
        org.junit.Assert.assertEquals("Ementas", shortLabel("LUMIN Ementas"))
        org.junit.Assert.assertEquals("WhatsApp", shortLabel("WhatsApp"))
    }

    @Test fun apkNames() {
        org.junit.Assert.assertEquals("Foto Magica", Catalog.prettyName("LUMIN-Foto-Magica-v1.2.apk"))
        org.junit.Assert.assertEquals("Radio", Catalog.prettyName("lumin_radio_1.0.3-release.apk"))
    }

    @Test fun imageContexts() {
        org.junit.Assert.assertEquals(ImgStyle.LOGO, ImgStyle.detect(norm("um logo para uma padaria")))
        org.junit.Assert.assertEquals(ImgStyle.WALL, ImgStyle.detect(norm("wallpaper do Porto ao pôr do sol")))
        org.junit.Assert.assertEquals(ImgStyle.AUTO, ImgStyle.detect(norm("um gato astronauta")))
    }

    @Test fun natal() {
        org.junit.Assert.assertEquals(ImgStyle.POSTAL, ImgStyle.detect(norm("postal de natal para a minha família")))
        org.junit.Assert.assertEquals(ImgStyle.NATAL, ImgStyle.detect(norm("o Porto com neve no Natal")))
        val c = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 1) }
        org.junit.Assert.assertEquals(24, Festive.daysToChristmas(c))
        org.junit.Assert.assertTrue(Festive.isSeason(c))
        org.junit.Assert.assertEquals("Hoje é Consoada 🕯️ Bom bacalhau!", Festive.headline(java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 24) }))
    }

    @Test fun homeDefaults() {
        org.junit.Assert.assertEquals("svc:animation", HomeStore.DEFAULT.first())
        HomeStore.DEFAULT.forEach { org.junit.Assert.assertNotNull(it, Catalog.byId(it.removePrefix("svc:"))) }
    }

    @Test fun irPatterns() {
        val p = IrRemote.pattern(IrBrand.LG, 0x20DF10EFL)
        org.junit.Assert.assertEquals(2 + 64 + 2, p.size)
        org.junit.Assert.assertEquals(9000, p[0])
        org.junit.Assert.assertEquals(4500, IrRemote.pattern(IrBrand.SAMSUNG, 0xE0E040BFL)[0])
        org.junit.Assert.assertNotNull(Catalog.byId("control"))
    }

    @Test fun adblock() {
        org.junit.Assert.assertTrue(BrowserStore.isAd("securepubads.g.doubleclick.net"))
        org.junit.Assert.assertTrue(BrowserStore.isAd("cdn.taboola.com"))
        org.junit.Assert.assertFalse(BrowserStore.isAd("www.publico.pt"))
        org.junit.Assert.assertNotNull(Catalog.byId("browser"))
    }

    @Test fun stories() {
        val st = Stories.offline("Rui", "Pai Natal", 0, seed = 7)
        org.junit.Assert.assertEquals(5, st.pages.size)
        org.junit.Assert.assertTrue(st.pages[0].text.contains("Rui"))
        val raw = "TÍTULO: A rena Faísca\nCENA: O Rui viu neve. | IMAGEM: boy in snow\nCENA: Encontrou uma rena. | IMAGEM: reindeer\nCENA: Voaram juntos. | IMAGEM: flying sleigh"
        org.junit.Assert.assertEquals(3, Stories.parse(raw, "Rui", "Pai Natal", "3D")?.pages?.size)
    }

    @Test
    fun agentParsesTools() {
        val t = Agent.parse("FERRAMENTA: pesquisar | quem ganhou o jogo do Porto")
        assertTrue(t is AgentStep.Tool && t.name == "pesquisar" && t.arg.startsWith("quem ganhou"))
        assertTrue(Agent.parse("Olá! Tudo bem?") is AgentStep.Say)
        assertTrue(Agent.parse("FERRAMENTA: inventada | x") is AgentStep.Say)
    }

    @Test
    fun webIntent() {
        assertEquals("fc porto", WebIntent.query("pesquisa na internet sobre FC Porto"))
        assertTrue(WebIntent.query("quem ganhou o jogo do Porto ontem?") != null)
        assertNull(WebIntent.query("abre o whatsapp hoje"))
        assertNull(WebIntent.query("olá, tudo bem"))
    }

    @Test
    fun commandsIgnorePoliteness() {
        assertEquals("ligar a mae", Actions.stripFillers(norm("LUMIN, podes ligar à mãe, por favor?")))
        assertEquals("abrir o whatsapp", Actions.stripFillers(norm("Consegues abrir o WhatsApp?")))
        assertEquals("abre o youtube", Actions.stripFillers(norm("abre o youtube")))
        assertEquals("ligar ao pedro", Actions.stripFillers(norm("Quero ligar ao Pedro")))
        assertEquals("que horas sao", Actions.stripFillers(norm("Olá LUMIN que horas são?")))
    }

    @Test
    fun safetyBlocksSexualContent() {
        listOf("mulher nua na praia", "gera uma imagem sexy", "nudez", "porno", "rapariga de bikini", "uma foto sem roupa").forEach {
            assertTrue(it, Safety.blocked(it))
        }
        listOf("Desenha um leão neon", "um gato astronauta", "logótipo para uma padaria", "Pai Natal com renas", "liga à mãe").forEach {
            assertFalse(it, Safety.blocked(it))
        }
    }
}
