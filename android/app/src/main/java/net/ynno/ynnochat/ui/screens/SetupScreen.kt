package net.ynno.ynnochat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.ynno.ynnochat.ui.AuthUiState
import net.ynno.ynnochat.ui.components.ErrorText
import net.ynno.ynnochat.ui.components.GradientButton
import net.ynno.ynnochat.ui.components.YnnoLogo
import net.ynno.ynnochat.ui.components.YnnoTextField
import net.ynno.ynnochat.ui.theme.YnnoBlack
import net.ynno.ynnochat.ui.theme.YnnoGreen
import net.ynno.ynnochat.ui.theme.YnnoOutline
import net.ynno.ynnochat.ui.theme.YnnoSurface
import net.ynno.ynnochat.ui.theme.YnnoText
import net.ynno.ynnochat.ui.theme.YnnoTextDim

@Composable
fun SetupScreen(
    state: AuthUiState,
    useTor: Boolean,
    onConnect: (String) -> Unit,
    onToggleTor: (Boolean) -> Unit,
    onClearError: () -> Unit,
) {
    var url by rememberSaveable { mutableStateOf(state.serverUrl.ifBlank { "http://" }) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1C12), YnnoBlack, YnnoBlack),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(YnnoGreen.copy(alpha = 0.16f), Color.Transparent),
                        radius = 900f,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(64.dp))
            YnnoLogo(86.dp)
            Spacer(Modifier.height(22.dp))
            Text("Ynnochat", color = YnnoText, fontSize = 34.sp, style = androidx.compose.material3.MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(6.dp))
            Text("Приватный мессенджер", color = YnnoTextDim, fontSize = 15.sp)

            Spacer(Modifier.height(44.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface.copy(alpha = 0.94f), RoundedCornerShape(28.dp))
                    .border(1.dp, YnnoOutline, RoundedCornerShape(28.dp))
                    .padding(22.dp),
            ) {
                Text("Подключение", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = YnnoText)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Введите адрес сервера, который показан в консоли Ubuntu.",
                    color = YnnoTextDim,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(20.dp))
                YnnoTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        onClearError()
                    },
                    label = "Адрес сервера",
                    leadingIcon = Icons.Rounded.Dns,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                )
                if (state.error != null) {
                    Spacer(Modifier.height(12.dp))
                    ErrorText(state.error)
                }
                Spacer(Modifier.height(20.dp))
                GradientButton(
                    text = "Подключиться",
                    onClick = { onConnect(url) },
                    loading = state.busy,
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YnnoSurface.copy(alpha = 0.94f), RoundedCornerShape(22.dp))
                    .border(1.dp, YnnoOutline, RoundedCornerShape(22.dp))
                    .clickable { onToggleTor(!useTor) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (useTor) YnnoGreen else YnnoTextDim,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Подключение через Tor", color = YnnoText, fontSize = 14.sp)
                    Text(
                        "Нужен запущенный Orbot. Адрес .onion работает только так.",
                        color = YnnoTextDim,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = useTor,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = YnnoBlack,
                        checkedTrackColor = YnnoGreen,
                        uncheckedThumbColor = YnnoTextDim,
                        uncheckedTrackColor = YnnoSurface,
                        uncheckedBorderColor = YnnoOutline,
                    ),
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "Например: http://192.168.1.10:8080",
                color = YnnoTextDim,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
        }
    }
}
