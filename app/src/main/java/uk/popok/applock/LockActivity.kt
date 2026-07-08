package uk.popok.applock

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.popok.applock.ui.theme.CustomApplockTheme

class LockActivity : ComponentActivity() {
    private val evaluator = CustomLogicEvaluator()
    private lateinit var repository: AppLockRepository
    private var lockedPackage: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = AppLockRepository(this)
        lockedPackage = intent.getStringExtra("PACKAGE_NAME")

        setContent {
            CustomApplockTheme {
                LockScreen(
                    packageName = lockedPackage ?: "Unknown App",
                    onRetry = { checkLogic() },
                    onGoBack = { goHome() }
                )
            }
        }

        checkLogic()
    }

    private fun checkLogic() {
        lifecycleScope.launch {
            val result = evaluator.evaluate(repository)
            if (!result.shouldBlock) {
                // Unlocked!
                lockedPackage?.let { AppLockManager.tempUnlock(it) }
                finish()
            } else {
                // Still blocked, update UI
                // We use a state in LockScreen for this
                _statusMessage.value = result.message
            }
        }
    }

    private val _statusMessage = mutableStateOf("Checking access...")

    @Composable
    fun LockScreen(packageName: String, onRetry: () -> Unit, onGoBack: () -> Unit) {
        val message by _statusMessage
        
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "App Locked",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = packageName,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(32.dp))
                Text(
                    text = message,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(32.dp))
                Button(onClick = onRetry) {
                    Text("Check Again")
                }
                TextButton(onClick = onGoBack) {
                    Text("Go Home")
                }
            }
        }
    }

    private fun goHome() {
        val startMain = Intent(Intent.ACTION_MAIN)
        startMain.addCategory(Intent.CATEGORY_HOME)
        startMain.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(startMain)
        finish()
    }

    override fun onBackPressed() {
        goHome()
    }
}
