package com.furki.kart38app

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.furki.kart38app.ui.screens.auth.AuthViewModel
import com.furki.kart38app.ui.screens.auth.ForgotPasswordScreen
import com.furki.kart38app.ui.screens.auth.LoginScreen
import com.furki.kart38app.ui.screens.auth.RegisterScreen
import com.furki.kart38app.ui.screens.cards.CardsScreen
import com.furki.kart38app.ui.screens.cards.CardsViewModel
import com.furki.kart38app.ui.screens.form.DynamicFormScreen
import com.furki.kart38app.ui.screens.form.DynamicFormViewModel
import com.furki.kart38app.ui.screens.guide.GuideScreen
import com.furki.kart38app.ui.screens.guide.GuideViewModel
import com.furki.kart38app.ui.screens.history.CardHistoryScreen
import com.furki.kart38app.ui.screens.history.CardHistoryViewModel
import com.furki.kart38app.ui.screens.points.ServicePointsScreen
import com.furki.kart38app.ui.screens.points.ServicePointsViewModel
import com.furki.kart38app.ui.screens.tariffs.TariffsScreen
import com.furki.kart38app.ui.screens.tariffs.TariffsViewModel

private object Routes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val CARDS = "cards"
    const val TARIFFS = "tariffs"
    const val POINTS = "points"
    const val GUIDE = "guide"
    const val DYNAMIC_FORM = "dynamic_form?title={title}&url={url}"
    const val CARD_HISTORY = "card_history?name={name}&no={no}&url={url}"

    fun dynamicFormRoute(title: String, url: String): String =
        "dynamic_form?title=${Uri.encode(title)}&url=${Uri.encode(url)}"

    fun cardHistoryRoute(name: String, no: String, url: String): String =
        "card_history?name=${Uri.encode(name)}&no=${Uri.encode(no)}&url=${Uri.encode(url)}"
}

private enum class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    CARDS(Routes.CARDS, "Kartlarım", Icons.Rounded.AccountBox),
    TARIFFS(Routes.TARIFFS, "Tarifeler", Icons.AutoMirrored.Rounded.List),
    POINTS(Routes.POINTS, "Yakınımda", Icons.Rounded.LocationOn),
    GUIDE(Routes.GUIDE, "Rehber", Icons.Rounded.Info),
}

@Composable
fun Kart38App(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val themeMode by container.themeMode.collectAsStateWithLifecycle()

    val authViewModel: AuthViewModel = viewModel(factory = container.viewModelFactory)
    val cardsViewModel: CardsViewModel = viewModel(factory = container.viewModelFactory)
    val tariffsViewModel: TariffsViewModel = viewModel(factory = container.viewModelFactory)
    val pointsViewModel: ServicePointsViewModel = viewModel(factory = container.viewModelFactory)
    val guideViewModel: GuideViewModel = viewModel(factory = container.viewModelFactory)
    val formViewModel: DynamicFormViewModel = viewModel(factory = container.viewModelFactory)
    val historyViewModel: CardHistoryViewModel = viewModel(factory = container.viewModelFactory)

    val showBottomBar = currentRoute in listOf(
        Routes.LOGIN,
        Routes.CARDS,
        Routes.TARIFFS,
        Routes.POINTS,
        Routes.GUIDE,
    )

    val startDestination = if (container.repository.hasActiveSession()) Routes.CARDS else Routes.LOGIN

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        val targetRoute = if (tab == TopTab.CARDS && !container.repository.hasActiveSession()) {
                            Routes.LOGIN
                        } else {
                            tab.route
                        }
                        val selected = if (tab == TopTab.CARDS) {
                            currentRoute == Routes.CARDS || currentRoute == Routes.LOGIN
                        } else {
                            currentRoute == tab.route
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(targetRoute) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.LOGIN) {
                LoginScreen(
                    viewModel = authViewModel,
                    themeMode = themeMode,
                    onCycleTheme = container::cycleThemeMode,
                    onLoginSuccess = {
                        navController.navigate(Routes.CARDS) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    },
                    onNavigateToRegister = { navController.navigate(Routes.REGISTER) },
                    onNavigateToForgotPassword = { navController.navigate(Routes.FORGOT_PASSWORD) },
                )
            }

            composable(Routes.REGISTER) {
                RegisterScreen(
                    viewModel = authViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.FORGOT_PASSWORD) {
                ForgotPasswordScreen(
                    viewModel = authViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.CARDS) {
                CardsScreen(
                    viewModel = cardsViewModel,
                    themeMode = themeMode,
                    onCycleTheme = container::cycleThemeMode,
                    onOpenNativeForm = { title, url ->
                        navController.navigate(Routes.dynamicFormRoute(title, url))
                    },
                    onOpenHistory = { name, no, url ->
                        navController.navigate(Routes.cardHistoryRoute(name, no, url))
                    },
                    onOpenTariffs = {
                        navController.navigate(Routes.TARIFFS) {
                            launchSingleTop = true
                        }
                    },
                    onSessionExpiredOrLogout = {
                        authViewModel.loadLoginForm()
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.CARDS) { inclusive = true }
                        }
                    },
                )
            }

            composable(Routes.TARIFFS) {
                TariffsScreen(viewModel = tariffsViewModel)
            }

            composable(Routes.POINTS) {
                ServicePointsScreen(viewModel = pointsViewModel)
            }

            composable(Routes.GUIDE) {
                GuideScreen(
                    viewModel = guideViewModel,
                    themeMode = themeMode,
                    onCycleTheme = container::cycleThemeMode,
                )
            }

            composable(
                route = Routes.DYNAMIC_FORM,
                arguments = listOf(
                    navArgument("title") { type = NavType.StringType; defaultValue = "Kart38 İşlem" },
                    navArgument("url") { type = NavType.StringType; defaultValue = "https://kart38.com" },
                ),
            ) { entry ->
                val title = entry.arguments?.getString("title") ?: "Kart38 İşlem"
                val url = entry.arguments?.getString("url") ?: "https://kart38.com"
                DynamicFormScreen(
                    title = title,
                    targetUrl = url,
                    viewModel = formViewModel,
                    onCompleted = {
                        cardsViewModel.loadCards(isPullRefresh = true)
                        navController.popBackStack()
                    },
                    onSessionExpired = {
                        authViewModel.loadLoginForm()
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.CARDS) { inclusive = true }
                        }
                    },
                )
            }

            composable(
                route = Routes.CARD_HISTORY,
                arguments = listOf(
                    navArgument("name") { type = NavType.StringType; defaultValue = "Kart38" },
                    navArgument("no") { type = NavType.StringType; defaultValue = "" },
                    navArgument("url") { type = NavType.StringType; defaultValue = "https://kart38.com/kart-hareketleri" },
                ),
            ) { entry ->
                val name = entry.arguments?.getString("name") ?: "Kart38"
                val no = entry.arguments?.getString("no") ?: ""
                val url = entry.arguments?.getString("url") ?: "https://kart38.com/kart-hareketleri"
                CardHistoryScreen(
                    cardName = name,
                    cardNo = no,
                    historyUrl = url,
                    viewModel = historyViewModel,
                    onBack = { navController.popBackStack() },
                    onSessionExpired = {
                        authViewModel.loadLoginForm()
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.CARDS) { inclusive = true }
                        }
                    },
                )
            }
        }
    }
}
