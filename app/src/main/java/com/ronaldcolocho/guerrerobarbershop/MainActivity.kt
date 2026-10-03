package com.ronaldcolocho.guerrerobarbershop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ronaldcolocho.guerrerobarbershop.navigation.AppNavigation
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.GuerreroBarberShopTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GuerreroBarberShopTheme {
                AppNavigation()
            }
        }
    }
}
