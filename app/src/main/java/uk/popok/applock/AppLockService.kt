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
            
            // Avoid infinite loop if LockActivity is the one opening
            if (packageName == this.packageName) return

            // ONLY check when the app is "opened" or switched to (package changes)
            // This prevents interruptions while using the app (e.g. internal window changes, dialogs)
            if (packageName == lastPackage) return
            lastPackage = packageName

            if (repository.isLocked(packageName)) {
                Log.d("AppLockService", "Package $packageName is locked")
                
                // If logic is already satisfied for this hour, don't lock
                if (AppLockManager.isCurrentlySatisfied()) {
                    Log.d("AppLockService", "Logic already satisfied for this hour, skipping lock")
                    return
                }

                if (!AppLockManager.isTempUnlocked(packageName)) {
                    Log.d("AppLockService", "Locking app: $packageName")
                    lockApp(packageName)
                } else {
                    Log.d("AppLockService", "App is temp unlocked")
                }
            }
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
