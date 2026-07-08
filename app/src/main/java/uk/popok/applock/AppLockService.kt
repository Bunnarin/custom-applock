package uk.popok.applock

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class AppLockService : AccessibilityService() {
    private lateinit var repository: AppLockRepository
    private var lastPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d("AppLockService", "Service Connected")
        repository = AppLockRepository(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val packageName = event.packageName?.toString() ?: return
            Log.d("AppLockService", "Window state changed: $packageName")
            
            // Avoid infinite loop if LockActivity is the one opening
            if (packageName == this.packageName) return

            if (repository.isLocked(packageName)) {
                Log.d("AppLockService", "Package $packageName is locked")
                if (!AppLockManager.isTempUnlocked(packageName)) {
                    Log.d("AppLockService", "Locking app: $packageName")
                    lockApp(packageName)
                } else {
                    Log.d("AppLockService", "App is temp unlocked")
                }
            }
            lastPackage = packageName
        }
    }

    private fun lockApp(packageName: String) {
        val intent = Intent(this, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            putExtra("PACKAGE_NAME", packageName)
        }
        startActivity(intent)
    }

    override fun onInterrupt() {}
}
