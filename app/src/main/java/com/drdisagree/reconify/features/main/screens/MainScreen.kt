package com.drdisagree.reconify.features.main.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.drdisagree.reconify.app.navigation.NavRoutes
import com.drdisagree.reconify.core.common.LocalNavController
import com.drdisagree.reconify.core.common.LocalSettings

@Composable
fun MainScreen() {
    val settings = LocalSettings.current
    val navController = LocalNavController.current

    LaunchedEffect(settings.isXposedOnlyMode) {
        val destination = if (settings.isXposedOnlyMode) {
            NavRoutes.MainGraph.Xposed.Root
        } else {
            NavRoutes.MainGraph.Home.Root
        }

        navController.navigate(destination) {
            popUpTo(NavRoutes.MainGraph.Root) { inclusive = true }
            launchSingleTop = true
        }
    }
}