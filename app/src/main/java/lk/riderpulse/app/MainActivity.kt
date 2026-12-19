package lk.riderpulse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.android.gms.ads.MobileAds

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Account.init(this)
        MobileAds.initialize(this) {}
        setContent {
            RiderTheme {
                // Sign in comes first. The app opens only for a verified account.
                AuthGate { AppRoot() }
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

@Composable
fun AppRoot() {
    val vm: AppViewModel = viewModel()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tabs = listOf(
        Tab("today", "Today", Icons.Filled.Home),
        Tab("history", "History", Icons.Filled.History),
        Tab("waybills", "Waybills", Icons.Filled.Folder),
        Tab("fuel", "Fuel", Icons.Filled.LocalGasStation),
        Tab("earnings", "Earnings", Icons.Filled.AccountBalanceWallet),
        Tab("settings", "Settings", Icons.Filled.Settings)
    )
    val showBar = tabs.any { it.route == route }
    val showAd = route == "today" || route == "earnings"

    Scaffold(
        bottomBar = {
            if (showBar) {
                Column {
                    // Ads only on Today and Earnings, never next to the status buttons
                    if (showAd) AdBanner()
                    NavigationBar {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = route == t.route,
                                onClick = {
                                    nav.navigate(t.route) {
                                        popUpTo("today")
                                        launchSingleTop = true
                                    }
                                },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "today", modifier = Modifier.padding(pad)) {
            composable("today") {
                TodayScreen(vm, onAdd = { nav.navigate("add") }, onOpen = { id -> nav.navigate("parcel/" + id) })
            }
            composable("add") {
                AddParcelScreen(vm, onDone = { nav.popBackStack() })
            }
            composable(
                "parcel/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { be ->
                ParcelScreen(vm, be.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
            }
            composable("history") {
                HistoryScreen(vm, onOpen = { id -> nav.navigate("parcel/" + id) })
            }
            composable("waybills") { WaybillsScreen(vm) }
            composable("fuel") { FuelScreen(vm) }
            composable("earnings") { EarningsScreen(vm) }
            composable("settings") { SettingsScreen(vm) }
        }
    }
}
