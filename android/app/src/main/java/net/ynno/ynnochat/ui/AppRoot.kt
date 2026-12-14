package net.ynno.ynnochat.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import net.ynno.ynnochat.YnnochatApp
import net.ynno.ynnochat.ui.components.YnnoLogo
import net.ynno.ynnochat.ui.screens.AuthScreen
import net.ynno.ynnochat.ui.screens.ChatScreen
import net.ynno.ynnochat.ui.screens.ChatsScreen
import net.ynno.ynnochat.ui.screens.NewChatScreen
import net.ynno.ynnochat.ui.screens.PeerProfileScreen
import net.ynno.ynnochat.ui.screens.ProfileScreen
import net.ynno.ynnochat.ui.screens.SetupScreen
import net.ynno.ynnochat.ui.screens.ThemeScreen
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoSurfaceHigh
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim

@Composable
fun AppRoot(vm: MainViewModel) {
    val auth by vm.auth.collectAsStateWithLifecycle()
    val useTor by vm.useTor.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var registeredId by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    LaunchedEffect(auth.stage) {
        if (auth.stage == AuthStage.LOGGED_IN &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            val notifier = (context.applicationContext as? YnnochatApp)?.container?.notifier
            if (notifier == null || notifier.consumeAutoPermissionRequest()) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is UiEvent.Message -> snackbar.showSnackbar(event.text)
                is UiEvent.Registered -> registeredId = event.id
                is UiEvent.OpenChat -> Unit
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(YnnoBlack),
    ) {
        when (auth.stage) {
            AuthStage.LOADING -> SplashScreen()
            AuthStage.NEED_SERVER -> SetupScreen(
                state = auth,
                useTor = useTor,
                onConnect = vm::connectToServer,
                onToggleTor = vm::setUseTor,
                onClearError = vm::clearAuthError,
            )
            AuthStage.LOGGED_OUT -> AuthScreen(
                state = auth,
                onLogin = vm::login,
                onRegister = vm::register,
                onClearError = vm::clearAuthError,
            )
            AuthStage.LOGGED_IN -> MainNav(vm, auth)
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (auth.stage == AuthStage.LOGGED_IN) 88.dp else 20.dp,
                ),
        )
    }

    val id = registeredId
    if (id != null) {
        AlertDialog(
            onDismissRequest = { registeredId = null },
            containerColor = YnnoSurfaceHigh,
            title = { Text("Аккаунт создан", color = YnnoText) },
            text = {
                Column {
                    Text("Ваш постоянный ID:", color = YnnoTextDim, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        id,
                        color = YnnoGreen,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Сохраните его. Вход в аккаунт — по ID или @username и паролю. ID изменить нельзя.",
                        color = YnnoTextDim,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(id))
                    registeredId = null
                }) {
                    Text("Скопировать и закрыть", color = YnnoGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { registeredId = null }) {
                    Text("Закрыть", color = YnnoTextDim)
                }
            },
        )
    }
}

@Composable
private fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(YnnoSurface, YnnoBlack, YnnoBlack),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            YnnoLogo(92.dp)
            Spacer(Modifier.height(18.dp))
            Text(
                "Ynnochat",
                color = YnnoText,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(26.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = YnnoGreen,
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
private fun MainNav(vm: MainViewModel, auth: AuthUiState) {
    val nav = rememberNavController()
    val chats by vm.chats.collectAsStateWithLifecycle()
    val connected by vm.connected.collectAsStateWithLifecycle()
    val openChat by vm.openChatRequest.collectAsStateWithLifecycle()

    LaunchedEffect(openChat) {
        val chatId = openChat ?: return@LaunchedEffect
        vm.clearOpenChatRequest()
        nav.navigate("chat/$chatId") { launchSingleTop = true }
    }

    NavHost(
        navController = nav,
        startDestination = "chats",
        modifier = Modifier.fillMaxSize(),
    ) {
        composable("chats") {
            ChatsScreen(
                state = auth,
                chats = chats,
                connected = connected,
                onOpenChat = { nav.navigate("chat/$it") },
                onProfile = { nav.navigate("profile") },
                onNewChat = { nav.navigate("newchat") },
                onRefresh = vm::refreshChats,
            )
        }
        composable(
            route = "chat/{chatId}",
            arguments = listOf(navArgument("chatId") { type = NavType.LongType }),
        ) { entry ->
            ChatScreen(
                vm = vm,
                chatId = entry.arguments?.getLong("chatId") ?: 0L,
                onBack = { nav.popBackStack() },
                onOpenProfile = { userId -> nav.navigate("peer/$userId") },
            )
        }
        composable(
            route = "peer/{userId}",
            arguments = listOf(navArgument("userId") { type = NavType.StringType }),
        ) { entry ->
            PeerProfileScreen(
                vm = vm,
                userId = entry.arguments?.getString("userId").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenChat = { chatId ->
                    nav.navigate("chat/$chatId") {
                        popUpTo("chats")
                    }
                },
            )
        }
        composable("profile") {
            ProfileScreen(
                vm = vm,
                auth = auth,
                onBack = { nav.popBackStack() },
                onOpenTheme = { nav.navigate("theme") },
            )
        }
        composable("theme") {
            ThemeScreen(onBack = { nav.popBackStack() })
        }
        composable("newchat") {
            NewChatScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                onOpenChat = { chatId ->
                    nav.navigate("chat/$chatId") {
                        popUpTo("chats")
                    }
                },
            )
        }
    }
}
