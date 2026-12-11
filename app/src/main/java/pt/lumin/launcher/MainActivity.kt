package pt.lumin.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import pt.lumin.launcher.ui.LuminApp
import pt.lumin.launcher.ui.LuminTheme

class MainActivity : ComponentActivity() {

    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        vm.applyAccent()
        setContent { LuminTheme { LuminApp(vm) } }
        handleAssist(intent)
    }

    private fun handleAssist(i: Intent?) {
        val a = i?.action ?: return
        if (a == "pt.lumin.ASK") {
            // Só aceita pedidos vindos do próprio LUMIN (chave secreta desta instalação).
            if (i.getStringExtra("k") == BrowserStore.askKey(this)) i.getStringExtra("q")?.let { vm.openChat(it.take(2000)) }
            return
        }
        if (a == Intent.ACTION_ASSIST || a == Intent.ACTION_VOICE_COMMAND ||
            a == "android.intent.action.SEARCH_LONG_PRESS"
        ) vm.assist()
    }

    override fun onStart() {
        super.onStart()
        runCatching { Widgets.host(this).startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { Widgets.host(this).stopListening() }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshApps()
        vm.brain.refreshState()
        vm.imageEngine.refresh()
        vm.refreshWeather()
        vm.loadFavorites()
        if (vm.look.value.accent == AccentMode.WALLPAPER) vm.applyAccent()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Carregar no botão "Início" com o launcher aberto volta ao ecrã principal.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.goHome()
        handleAssist(intent)
    }
}
