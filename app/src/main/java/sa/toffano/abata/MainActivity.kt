package sa.toffano.abata

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import sa.toffano.abata.ui.AbataTab
import sa.toffano.abata.ui.CleanScreen
import sa.toffano.abata.ui.FindScreen
import sa.toffano.abata.ui.SettingsScreen
import sa.toffano.abata.ui.SortScreen
import sa.toffano.abata.ui.StatusBar

val AbataColors = lightColorScheme(
    primary = Color(0xFF0F3D5E),
    secondary = Color(0xFF1B8FB8),
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEFF4F8),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = AbataColors) {
                val vm: GalleryViewModel = viewModel()
                // Keep the screen on while Abata is scanning or describing, so Android doesn't cut its network.
                val view = LocalView.current
                DisposableEffect(vm.busy) { view.keepScreenOn = vm.busy; onDispose { view.keepScreenOn = false } }
                var tab by rememberSaveable { mutableIntStateOf(1) }

                val perms = buildList {
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.READ_MEDIA_IMAGES)
                    else add(Manifest.permission.READ_EXTERNAL_STORAGE)
                }.toTypedArray()
                val askPerms = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { vm.refresh() }
                LaunchedEffect(Unit) { askPerms.launch(perms) }

                val tabs = listOf(
                    "Abata" to Icons.Filled.Home,
                    "Find" to Icons.Filled.Search,
                    "Clean up" to Icons.Filled.Delete,
                    "Sort" to Icons.Filled.List,
                    "Settings" to Icons.Filled.Settings,
                )
                Scaffold(
                    bottomBar = {
                        NavigationBar(containerColor = Color(0xFFF6F9FB)) {
                            tabs.forEachIndexed { i, (label, icon) ->
                                NavigationBarItem(
                                    selected = tab == i, onClick = { tab = i },
                                    icon = { Icon(icon, label) }, label = { Text(label) })
                            }
                        }
                    }
                ) { pad ->
                    Column(Modifier.padding(pad).fillMaxSize()) {
                        if (tab != 0) StatusBar(vm)
                        when (tab) {
                            0 -> AbataTab(vm.settings.abataUrl)
                            1 -> FindScreen(vm)
                            2 -> CleanScreen(vm)
                            3 -> SortScreen(vm)
                            else -> SettingsScreen(vm)
                        }
                    }
                }
            }
        }
    }
}
