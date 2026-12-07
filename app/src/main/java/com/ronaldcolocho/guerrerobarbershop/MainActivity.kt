package com.ronaldcolocho.guerrerobarbershop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.SystemBarStyle
import com.ronaldcolocho.guerrerobarbershop.navigation.AppNavigation
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.GuerreroBarberShopTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?.let {
            com.ronaldcolocho.guerrerobarbershop.notifications.CutReminderWork.sync(applicationContext, it)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val appearance = getSharedPreferences("appearance", MODE_PRIVATE)
        setContent {
            var highContrast by remember { mutableStateOf(appearance.getBoolean("highContrast", false)) }
            GuerreroBarberShopTheme(highContrast = highContrast) {
                AppNavigation(
                    highContrast = highContrast,
                    onHighContrastChange = { value ->
                        highContrast = value
                        appearance.edit().putBoolean("highContrast", value).apply()
                    }
                )
            }
        }
    }
}
