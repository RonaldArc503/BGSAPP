package com.ronaldcolocho.guerrerobarbershop.navigation

import android.net.Uri

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String) {
    data object Auth : Screen("auth")
    data object Home : Screen("home")
    data object Gallery : Screen("gallery")
    data object Appointments : Screen("appointments")
    data object Services : Screen("services")
    data object FaceAnalysis : Screen("face_analysis")
    data object Profile : Screen("profile")
    data object Haircuts : Screen("haircuts")
    data object ClientRecords : Screen("client_records")
    data object GalleryUpload : Screen("gallery_upload")
    data object GalleryDelete : Screen("gallery_delete")
    data object GalleryChangeCategory : Screen("gallery_change_category")
    data object ClientHistory : Screen("client_records/{clientId}") {
        fun forClient(clientId: String): String = "client_records/${Uri.encode(clientId)}"
    }
    data object Settings : Screen("settings")
    data object SettingsSecurity : Screen("settings_security")
    data object SettingsAppearance : Screen("settings_appearance")
    data object SettingsHelp : Screen("settings_help")
    data object Loyalty : Screen("loyalty")
    data object LoyaltyQr : Screen("loyalty_qr")
    data object LoyaltyRegister : Screen("loyalty_register")
    data object Barbers : Screen("barbers")
}

data class BottomNavItem(
    val screen: Screen,
    val title: String,
    val icon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(Screen.Home, "Inicio", Icons.Outlined.Home),
    BottomNavItem(Screen.Services, "Servicios", Icons.Outlined.ContentCut),
    BottomNavItem(Screen.Loyalty, "Lealtad", Icons.Outlined.EmojiEvents),
    BottomNavItem(Screen.Gallery, "Galería", Icons.Outlined.Image),
    BottomNavItem(Screen.Profile, "Perfil", Icons.Outlined.PersonOutline)
)
