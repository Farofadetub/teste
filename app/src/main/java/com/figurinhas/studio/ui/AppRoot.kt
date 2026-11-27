package com.figurinhas.studio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast

val Blue = Color(0xFF2F6BFF)
val WhatsGreen = Color(0xFF2FD15A)

@Composable
fun AppRoot(vm: AppViewModel = viewModel()) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue,
            secondary = WhatsGreen,
            background = Color.White,
            surface = Color.White,
        )
    ) {
        val context = LocalContext.current
        val busy by vm.busy.collectAsState()
        val message by vm.message.collectAsState()

        LaunchedEffect(message) {
            message?.let {
                Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                vm.consumeMessage()
            }
        }
        BackHandler(enabled = vm.screen != Screen.Home && busy == null) { vm.back() }

        Surface(Modifier.fillMaxSize(), color = Color.White) {
            when (val s = vm.screen) {
                Screen.Home -> HomeScreen(vm)
                is Screen.Pack -> PackScreen(vm, s.id)
                is Screen.Editor -> EditorScreen(vm, s)
            }
        }

        busy?.let { text ->
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .clickable(remember { MutableInteractionSource() }, null) {},
                contentAlignment = Alignment.Center,
            ) {
                Surface(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(text)
                    }
                }
            }
        }
    }
}
