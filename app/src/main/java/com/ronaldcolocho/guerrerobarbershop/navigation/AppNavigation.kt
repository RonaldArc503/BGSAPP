package com.ronaldcolocho.guerrerobarbershop.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ronaldcolocho.guerrerobarbershop.presentation.appointments.AppointmentsScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.auth.AuthScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.barbers.BarbersScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.faceanalysis.FaceAnalysisScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.home.HomeScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.ProfileScreen
import com.ronaldcolocho.guerrerobarbershop.presentation.services.ServicesScreen

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ronaldcolocho.guerrerobarbershop.facefilter.FilterFaceActivity

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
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
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    bottomNavItems.forEach { item ->
                        val selected = currentRoute == item.screen.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateToTopLevel(item.screen.route) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title
                                )
                            },
                            label = {
                                Text(text = item.title)
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            )
                        )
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
                    }
                )
            }

            composable(Screen.Services.route) {
                ServicesScreen()
            }

            composable(Screen.Gallery.route) {
                GalleryScreen()
            }

            composable(Screen.FaceAnalysis.route) {
                FaceAnalysisScreen(
                    onBack = { navController.popBackStack() },
                    onViewServices = { navController.navigateToTopLevel(Screen.Services.route) }
                )
            }

            composable(Screen.Profile.route) {
                ProfileScreen(
                    onLogoutClick = {
                        navController.navigate(Screen.Auth.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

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
