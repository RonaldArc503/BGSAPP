package com.ronaldcolocho.guerrerobarbershop.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    data object Auth : Screen("auth")
    data object Home : Screen("home")
    data object Gallery : Screen("gallery")
    data object Appointments : Screen("appointments")
    data object Services : Screen("services")
    data object FaceAnalysis : Screen("face_analysis")
    data object Profile : Screen("profile")
    data object Barbers : Screen("barbers")
}

data class BottomNavItem(
    val screen: Screen,
    val title: String,
    val icon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(Screen.Home, "Inicio", Icons.Default.Home),
    BottomNavItem(Screen.Services, "Servicios", Icons.Default.ContentCut),
    BottomNavItem(Screen.Gallery, "Galería", Icons.Default.PhotoLibrary),
    BottomNavItem(Screen.Profile, "Perfil", Icons.Default.Person)
)
