package de.bornbattery.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import de.bornbattery.app.data.ObdRepository
import de.bornbattery.app.ui.BatteryScreen
import de.bornbattery.app.ui.BornBatteryTheme
import de.bornbattery.app.ui.CellsScreen
import de.bornbattery.app.ui.ConnectScreen
import de.bornbattery.app.ui.LiveScreen
import de.bornbattery.app.ui.TerminalScreen

/**
 * Einstiegspunkt der App.
 *
 * Die untere Leiste fuehrt zu den fuenf Bereichen. Die Daten-Tabs bekommen die
 * gemeinsame Verbindung mit, weil jeder von ihnen oben den Zustandsstreifen
 * zeigt: ohne Verbindung sind alle Zahlen Striche, und das soll man sofort
 * sehen.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as BornApp).repository
        setContent {
            BornBatteryTheme {
                BornBatteryApp(repository)
            }
        }
    }
}

/** Die fuenf Bereiche der App, in der Reihenfolge der unteren Leiste. */
enum class Screen(val label: String, val icon: ImageVector) {
    /*
     * Das Kurzwort der unteren Leiste ist "Adapter": "Verbinden" braucht in
     * der schmalsten Leiste (360 dp) zwei Zeilen und bricht dann haesslich um.
     */
    Connect("Adapter", Icons.AutoMirrored.Filled.BluetoothSearching),
    Live("Live", Icons.Filled.Bolt),
    Cells("Zellen", Icons.Filled.GridOn),
    Battery("Batterie", Icons.Filled.BatteryChargingFull),
    Terminal("Terminal", Icons.Filled.Terminal)
}

@Composable
fun BornBatteryApp(repository: ObdRepository) {
    /*
     * Der gewaehlte Tab als Zahl gemerkt. Ein enum ist kein zulaessiger
     * Saveable-Wert, die Zahl ueberlebt dagegen auch einen Neustart der App.
     */
    var currentIndex by rememberSaveable { mutableStateOf(Screen.Connect.ordinal) }
    val current = Screen.entries[currentIndex]
    val stateHolder = rememberSaveableStateHolder()

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Screen.entries.forEach { screen ->
                    NavigationBarItem(
                        selected = current == screen,
                        onClick = { currentIndex = screen.ordinal },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                        )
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
            /*
             * Der Zustandsbehaelter je Tab: ohne ihn ist der Tab beim Wechseln
             * fort, und mit ihm die auf/zu-Stellung seiner Abschnitte. Der
             * Schluessel ist der Tabname, weil jeder Tab seinen eigenen
             * Merksatz hat.
             */
            stateHolder.SaveableStateProvider(current.name) {
                when (current) {
                    Screen.Connect -> ConnectScreen(repository)
                    Screen.Terminal -> TerminalScreen(repository)
                    Screen.Live -> LiveScreen(repository)
                    Screen.Cells -> CellsScreen(repository)
                    Screen.Battery -> BatteryScreen(repository)
                }
            }
        }
    }
}
