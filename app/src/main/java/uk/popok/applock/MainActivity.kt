package uk.popok.applock

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import uk.popok.applock.ui.theme.CustomApplockTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = AppLockRepository(this)
        setContent {
            CustomApplockTheme {
                AppListScreen(repository)
            }
        }
    }
}

data class AppInfo(
    val packageName: String,
    val name: String,
    val icon: android.graphics.drawable.Drawable,
    val isLocked: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppListScreen(repository: AppLockRepository) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
    var isServiceEnabled by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var minPosts by remember { mutableIntStateOf(repository.getMinPosts()) }

    LaunchedEffect(Unit) {
        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.MATCH_ALL)
        val lockedPackages = repository.getLockedPackages()
        apps = installedApps
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || it.packageName == context.packageName }
            .map {
                AppInfo(
                    packageName = it.packageName,
                    name = pm.getApplicationLabel(it).toString(),
                    icon = pm.getApplicationIcon(it),
                    isLocked = lockedPackages.contains(it.packageName)
                )
            }.sortedBy { it.name }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("App Lock Settings") })
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            // Settings Section
            Card(
                modifier = Modifier.padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Settings", style = MaterialTheme.typography.titleMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Required Approvals: $minPosts", modifier = Modifier.weight(1f))
                        IconButton(onClick = { 
                            if (minPosts > 5) {
                                minPosts--
                                repository.setMinPosts(minPosts)
                            }
                        }) {
                            Text("-")
                        }
                        IconButton(onClick = { 
                            minPosts++
                            repository.setMinPosts(minPosts)
                        }) {
                            Text("+")
                        }
                    }
                }
            }

            if (!isServiceEnabled) {
                Card(
                    modifier = Modifier.padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Accessibility Service Required", style = MaterialTheme.typography.titleMedium)
                        Text("Please enable the service to allow app locking.")
                        Button(onClick = {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            context.startActivity(intent)
                        }) {
                            Text("Enable Now")
                        }
                    }
                }
            }

            LazyColumn {
                items(apps, key = { it.packageName }) { app ->
                    AppItem(
                        app = app,
                        repository = repository,
                        onLockChange = { isLocked ->
                            if (isLocked) {
                                repository.addLockedPackage(app.packageName)
                            } else {
                                repository.removeLockedPackage(app.packageName)
                            }
                            apps = apps.map {
                                if (it.packageName == app.packageName) it.copy(isLocked = isLocked) else it
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppItem(app: AppInfo, repository: AppLockRepository, onLockChange: (Boolean) -> Unit) {
    var unlockRequestTime by remember(app.packageName) { mutableLongStateOf(repository.getUnlockRequestTime(app.packageName)) }
    var currentTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    
    val secondsLeft = if (unlockRequestTime > 0) {
        val diff = (unlockRequestTime + 60000 - currentTime) / 1000
        if (diff > 0) diff else 0
    } else 0

    LaunchedEffect(app.packageName, unlockRequestTime) {
        if (unlockRequestTime > 0) {
            while (true) {
                currentTime = System.currentTimeMillis()
                kotlinx.coroutines.delay(1000)
            }
        }
    }

    ListItem(
        headlineContent = { Text(app.name) },
        supportingContent = { 
            if (secondsLeft > 0) {
                Text("Unlock available in ${secondsLeft}s", color = MaterialTheme.colorScheme.error)
            } else if (unlockRequestTime > 0) {
                Text("Ready to unlock", color = MaterialTheme.colorScheme.primary)
            } else {
                Text(app.packageName)
            }
        },
        leadingContent = {
            Image(
                bitmap = app.icon.toBitmap().asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(40.dp)
            )
        },
        trailingContent = {
            Switch(
                checked = app.isLocked,
                onCheckedChange = { checked ->
                    if (checked) {
                        // Locking is immediate
                        onLockChange(true)
                        unlockRequestTime = 0
                        repository.clearUnlockRequest(app.packageName)
                    } else {
                        // Unlocking requires 1 minute wait
                        if (unlockRequestTime == 0L) {
                            // First click: start timer
                            val now = System.currentTimeMillis()
                            unlockRequestTime = now
                            repository.setUnlockRequestTime(app.packageName, now)
                        } else if (secondsLeft == 0L) {
                            // Second click after 60s: unlock
                            onLockChange(false)
                            unlockRequestTime = 0
                            repository.clearUnlockRequest(app.packageName)
                        }
                    }
                }
            )
        }
    )
}

fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
    for (service in enabledServices) {
        if (service.resolveInfo.serviceInfo.packageName == context.packageName) {
            return true
        }
    }
    return false
}
