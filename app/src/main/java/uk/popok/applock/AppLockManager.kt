package uk.popok.applock

import android.content.Context
import android.util.Log
import java.time.ZoneOffset
import java.time.ZonedDateTime

object AppLockManager {
    private var tempUnlockedPackage: String? = null
    private var tempUnlockTime: Long = 0
    
    // Cache for the custom logic result
    private var lastSuccessHour: Int = -1
    private var lastSuccessDay: Int = -1

    fun tempUnlock(packageName: String) {
        tempUnlockedPackage = packageName
        tempUnlockTime = System.currentTimeMillis()
    }

    fun isTempUnlocked(packageName: String): Boolean {
        if (packageName == tempUnlockedPackage) {
            // Stay unlocked for 30 seconds to allow the app to open
            if (System.currentTimeMillis() - tempUnlockTime < 30000) {
                return true
            }
        }
        return false
    }
    
    fun setLogicSuccess(hour: Int, day: Int) {
        Log.d("AppLockManager", "Logic success cached for Day: $day, Hour: $hour")
        lastSuccessHour = hour
        lastSuccessDay = day
    }

    fun isLogicCached(currentHour: Int, currentDay: Int): Boolean {
        val isCached = lastSuccessHour == currentHour && lastSuccessDay == currentDay
        if (isCached) {
            Log.d("AppLockManager", "Using cached logic success for hour $currentHour")
        }
        return isCached
    }

    fun isCurrentlySatisfied(): Boolean {
        val now = ZonedDateTime.now(ZoneOffset.UTC)
        return isLogicCached(now.hour, now.dayOfYear)
    }

    fun clearTempUnlock() {
        tempUnlockedPackage = null
    }
}
