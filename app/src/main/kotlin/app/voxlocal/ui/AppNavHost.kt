package app.voxlocal.ui

import androidx.annotation.DrawableRes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.voxlocal.R
import app.voxlocal.ui.history.HistoryRoute
import app.voxlocal.ui.home.HomeRoute
import app.voxlocal.ui.models.ModelDetailRoute
import app.voxlocal.ui.models.ModelsRoute
import app.voxlocal.ui.onboarding.OnboardingRoute
import app.voxlocal.ui.settings.SettingsRoute
import app.voxlocal.ui.shell.AppViewModel
import app.voxlocal.ui.shell.StartGate

object Routes {
    const val ModelDetail = "model"
}

@Composable
fun AppNavHost(
    factory: ViewModelProvider.Factory,
) {
    val appViewModel = factory.model<AppViewModel>()
    val gate by appViewModel.gate.collectAsStateWithLifecycle()
    when (gate) {
        StartGate.Loading -> Surface(modifier = Modifier.fillMaxSize()) {}
        StartGate.Onboarding -> OnboardingRoute(factory.model())
        StartGate.Ready -> MainScaffold(factory)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(
    factory: ViewModelProvider.Factory,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val selected = when (route) {
        Routes.ModelDetail -> AppSection.Models
        else -> AppSection.entries.firstOrNull { it.route == route } ?: AppSection.Home
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.app_name)) },
                navigationIcon = {
                    if (route == Routes.ModelDetail) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.action_back),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                AppSection.entries.forEach { section ->
                    NavigationBarItem(
                        selected = selected == section,
                        onClick = {
                            navController.navigate(section.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(section.icon),
                                contentDescription = null,
                            )
                        },
                        label = { Text(text = stringResource(section.label)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppSection.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(AppSection.Home.route) {
                HomeRoute(
                    viewModel = factory.model(),
                    onSetup = {
                        navController.navigate(AppSection.Settings.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(AppSection.Models.route) {
                ModelsRoute(
                    viewModel = factory.model(),
                    onOpenDetail = { navController.navigate(Routes.ModelDetail) },
                )
            }
            composable(Routes.ModelDetail) {
                ModelDetailRoute(viewModel = factory.model())
            }
            composable(AppSection.History.route) {
                HistoryRoute(viewModel = factory.model())
            }
            composable(AppSection.Settings.route) {
                SettingsRoute(viewModel = factory.model())
            }
        }
    }
}

@Composable
private inline fun <reified T : ViewModel> ViewModelProvider.Factory.model(): T = viewModel(factory = this)

private enum class AppSection(
    val route: String,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    Home("home", R.string.nav_home, R.drawable.ic_nav_home),
    Models("models", R.string.nav_models, R.drawable.ic_nav_models),
    History("history", R.string.nav_history, R.drawable.ic_nav_history),
    Settings("settings", R.string.nav_settings, R.drawable.ic_nav_settings),
}
