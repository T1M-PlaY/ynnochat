package net.ynno.ynnochat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import net.ynno.ynnochat.ui.AppRoot
import net.ynno.ynnochat.ui.MainViewModel
import net.ynno.ynnochat.ui.theme.YnnochatTheme

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels {
        MainViewModel.factory((application as YnnochatApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#050706")),
        )
        setContent {
            YnnochatTheme {
                AppRoot(vm)
            }
        }
    }
}
