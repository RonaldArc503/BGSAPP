package com.ronaldcolocho.guerrerobarbershop.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.TabLabel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ronaldcolocho.guerrerobarbershop.presentation.appointments.AppointmentsScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.auth.AuthScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.barbers.BarbersScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.faceanalysis.FaceAnalysisScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.CHANGE_GALLERY_CATEGORY_ARG
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryManagementScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.haircuts.ClientDirectoryScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.haircuts.ClientDirectoryViewModel
import com.ronaldcolocho.guerrerobarbershop.presentation.haircuts.ClientHistoryScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.haircuts.MyHaircutsScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.home.HomeScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.ProfileScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.SettingsAppearanceScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.SettingsHelpScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.SettingsScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.SettingsSecurityScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.services.ServicesScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.loyalty.LoyaltyQrScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.loyalty.LoyaltyRegisterScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.loyalty.LoyaltyScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.loyalty.LoyaltyViewModel

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ronaldcolocho.guerrerobarbershop.facefilter.FilterFaceActivity

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    highContrast: Boolean = false,
    onHighContrastChange: (Boolean) -> Unit = {},
    startDestination: String = remember {
        if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null) {
            Screen.Home.route
        } else {
            Screen.Auth.route
        }
    }
) {
    val context = LocalContext.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val bottomNavRoutes = bottomNavItems.map { it.screen.route }
    val showBottomBar = currentRoute in bottomNavRoutes

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
                        bottomNavItems.forEach { item ->
                            val selected = currentRoute == item.screen.route
                            val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                modifier = Modifier.weight(1f)
                                    .selectable(
                                        selected = selected,
                                        role = Role.Tab,
                                        onClick = { navController.navigateToTopLevel(item.screen.route) }
                                    )
                                    .heightIn(min = 64.dp)
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
                            ) {
                                Icon(item.icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = tint)
                                Text(item.title, color = tint, style = TabLabel, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            composable(Screen.Auth.route) {
                AuthScreen(
                    onAuthSuccess = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Auth.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Home.route) {
                HomeScreen(
                    onNavigateToServices = {
                        navController.navigateToTopLevel(Screen.Services.route)
                    },
                    onNavigateToGallery = {
                        navController.navigateToTopLevel(Screen.Gallery.route)
                    },
                    onNavigateToGalleryCategory = { category ->
                        navController.openGalleryCategory(category)
                    },
                    onNavigateToFaceFilter = {
                        context.startActivity(FilterFaceActivity.newIntent(context))
                    }
                )
            }

            composable(Screen.Appointments.route) {
                AppointmentsScreen(
                    onNewAppointmentClick = {
                        navController.navigate(Screen.Services.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Services.route) {
                ServicesScreen()
            }

            composable(Screen.Gallery.route) { entry ->
                val savedState = entry.savedStateHandle
                val requestedCategory by savedState.getStateFlow<String?>(GALLERY_CATEGORY_REQUEST, null)
                    .collectAsStateWithLifecycle()
                GalleryScreen(
                    requestedCategory = requestedCategory,
                    onCategoryRequestHandled = { savedState[GALLERY_CATEGORY_REQUEST] = null }
                )
            }

            composable(Screen.FaceAnalysis.route) {
                FaceAnalysisScreen(
                    onBack = { navController.popBackStack() },
                    onViewServices = { navController.navigateToTopLevel(Screen.Services.route) }
                )
            }

            composable(Screen.Profile.route) {
                ProfileScreen(
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToHaircuts = { navController.navigate(Screen.Haircuts.route) },
                    onNavigateToClientRecords = { navController.navigate(Screen.ClientRecords.route) },
                    onNavigateToGalleryUpload = { navController.navigate(Screen.GalleryUpload.route) { launchSingleTop = true } },
                    onNavigateToGalleryDelete = { navController.navigate(Screen.GalleryDelete.route) { launchSingleTop = true } },
                    onNavigateToGalleryChangeCategory = { navController.navigate(Screen.GalleryChangeCategory.route) { launchSingleTop = true } },
                    onNavigateToGallery = { navController.navigateToTopLevel(Screen.Gallery.route) }
                )
            }

            composable(Screen.GalleryUpload.route) {
                GalleryUploadScreen(
                    onBack = { navController.popBackStack() },
                    onViewGallery = { category ->
                        navController.popBackStack()
                        navController.openGalleryCategory(category)
                    }
                )
            }

            composable(Screen.GalleryDelete.route) {
                GalleryManagementScreen(onBack = { navController.popBackStack() })
            }

            composable(
                Screen.GalleryChangeCategory.route,
                arguments = listOf(navArgument(CHANGE_GALLERY_CATEGORY_ARG) { defaultValue = true })
            ) {
                GalleryManagementScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onSecurity = { navController.navigate(Screen.SettingsSecurity.route) },
                    onAppearance = { navController.navigate(Screen.SettingsAppearance.route) },
                    onHelp = { navController.navigate(Screen.SettingsHelp.route) },
                    onLogout = {
                        navController.navigate(Screen.Auth.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.SettingsSecurity.route) {
                SettingsSecurityScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.SettingsAppearance.route) {
                SettingsAppearanceScreen(
                    onBack = { navController.popBackStack() },
                    highContrast = highContrast,
                    onHighContrastChange = onHighContrastChange
                )
            }

            composable(Screen.SettingsHelp.route) {
                SettingsHelpScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.Haircuts.route) {
                MyHaircutsScreen(onBack = { navController.popBackStack() })
            }

            composable(Screen.ClientRecords.route) {
                ClientDirectoryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenClient = { clientId ->
                        navController.navigate(Screen.ClientHistory.forClient(clientId)) { launchSingleTop = true }
                    }
                )
            }

            composable(Screen.ClientHistory.route) { entry ->
                val directoryEntry = remember(entry) { navController.getBackStackEntry(Screen.ClientRecords.route) }
                val directoryViewModel: ClientDirectoryViewModel = hiltViewModel(directoryEntry)
                val directoryState by directoryViewModel.uiState.collectAsStateWithLifecycle()
                val clientId = entry.arguments?.getString("clientId")
                val directory = directoryState.directory
                ClientHistoryScreen(
                    clientName = directory?.clients?.firstOrNull { it.id == clientId }?.name,
                    canDelete = directory?.canDelete == true,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Loyalty.route) {
                LoyaltyScreen(
                    onShowQr = { navController.navigate(Screen.LoyaltyQr.route) },
                    onRegister = { navController.navigate(Screen.LoyaltyRegister.route) }
                )
            }
            composable(Screen.LoyaltyQr.route) { entry ->
                val clubEntry = remember(entry) { navController.getBackStackEntry(Screen.Loyalty.route) }
                val clubViewModel: LoyaltyViewModel = hiltViewModel(clubEntry)
                LoyaltyQrScreen(onBack = { navController.popBackStack() }, viewModel = clubViewModel)
            }
            composable(Screen.LoyaltyRegister.route) { LoyaltyRegisterScreen(onBack = { navController.popBackStack() }) }

            composable(Screen.Barbers.route) {
                BarbersScreen(
                    onBackClick = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}

private const val GALLERY_CATEGORY_REQUEST = "gallery_category_request"

private fun NavHostController.openGalleryCategory(category: String) {
    navigateToTopLevel(Screen.Gallery.route)
    currentBackStackEntry?.savedStateHandle?.set(GALLERY_CATEGORY_REQUEST, category)
}

private fun NavHostController.navigateToTopLevel(route: String) {
    if (currentDestination?.route == route) return

    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
