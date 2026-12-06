package com.ctools.itsnomy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ctools.itsnomy.calculator.CalculatorScreen
import com.ctools.itsnomy.calendar.CalendarScreen
import com.ctools.itsnomy.clipboard.ClipboardScreen
import com.ctools.itsnomy.contacts.ContactsScreen
import com.ctools.itsnomy.settings.AppSettingsStore
import com.ctools.itsnomy.settings.AppThemeConfig
import com.ctools.itsnomy.settings.SettingsScreen
import com.ctools.itsnomy.ui.theme.CToolsTheme

private enum class ToolTab(val label: String, val badge: String) {
    CALCULATOR("Calculator", "±×"),
    CALENDAR("Calendars", "31"),
    CONTACTS("Contacts", "👤"),
    CLIPBOARD("Clipboard", "📋")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            var themeConfig by remember { mutableStateOf(AppSettingsStore.loadThemeConfig(context)) }
            var dataVersion by remember { mutableStateOf(0) }

            CToolsTheme(themeConfig = themeConfig) {
                CToolsApp(
                    themeConfig = themeConfig,
                    dataVersion = dataVersion,
                    onThemeChange = { updated ->
                        themeConfig = updated
                        AppSettingsStore.saveThemeConfig(context, updated)
                    },
                    onDataRestored = {
                        themeConfig = AppSettingsStore.loadThemeConfig(context)
                        dataVersion++
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CToolsApp(
    themeConfig: AppThemeConfig,
    dataVersion: Int,
    onThemeChange: (AppThemeConfig) -> Unit,
    onDataRestored: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(ToolTab.CALCULATOR) }
    var showSettings by remember { mutableStateOf(false) }

    if (showSettings) {
        Scaffold { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                SettingsScreen(
                    themeConfig = themeConfig,
                    onThemeChange = onThemeChange,
                    onDataRestored = onDataRestored,
                    onClose = { showSettings = false }
                )
            }
        }
    } else {
        Scaffold(
            topBar = {
                SmallTopAppBar(
                    title = {
                        Text(
                            text = "C Tools • ${selectedTab.label}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Text("⚙", fontSize = 20.sp)
                        }
                    },
                    colors = TopAppBarDefaults.smallTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    ToolTab.values().forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Text(
                                    text = tab.badge,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    ToolTab.CALCULATOR -> CalculatorScreen(dataVersion = dataVersion)
                    ToolTab.CALENDAR -> CalendarScreen(dataVersion = dataVersion)
                    ToolTab.CONTACTS -> ContactsScreen()
                    ToolTab.CLIPBOARD -> ClipboardScreen(dataVersion = dataVersion)
                }
            }
        }
    }
}
