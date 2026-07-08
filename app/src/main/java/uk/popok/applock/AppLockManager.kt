package uk.popok.applock

object AppLockManager {
    private var tempUnlockedPackage: String? = null
    private var tempUnlockTime: Long = 0

    fun tempUnlock(packageName: String) {
        tempUnlockedPackage = packageName
        tempUnlockTime = System.currentTimeMillis()
    }

    fun isTempUnlocked(packageName: String): Boolean {
        if (packageName == tempUnlockedPackage) {
            // Let's say it stays unlocked for 30 seconds or until another app is opened
            if (System.currentTimeMillis() - tempUnlockTime < 30000) {
                return true
            }
        }
        return false
    }
    
    fun clearTempUnlock() {
        tempUnlockedPackage = null
    }
}
