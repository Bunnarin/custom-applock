package uk.popok.applock

import android.content.Context
import android.content.SharedPreferences

class AppLockRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("app_lock_prefs", Context.MODE_PRIVATE)

    fun getLockedPackages(): Set<String> {
        return prefs.getStringSet("locked_packages", emptySet()) ?: emptySet()
    }

    private fun setLockedPackages(packages: Set<String>) {
        prefs.edit().putStringSet("locked_packages", packages).apply()
    }

    fun isLocked(packageName: String): Boolean {
        return getLockedPackages().contains(packageName)
    }

    fun addLockedPackage(packageName: String) {
        val packages = getLockedPackages().toMutableSet()
        packages.add(packageName)
        setLockedPackages(packages)
    }

    fun removeLockedPackage(packageName: String) {
        val packages = getLockedPackages().toMutableSet()
        packages.remove(packageName)
        setLockedPackages(packages)
        clearUnlockRequest(packageName)
    }

    fun getMinPosts(): Int {
        val count = prefs.getInt("min_posts", 5)
        return if (count < 5) 5 else count
    }

    fun setMinPosts(count: Int) {
        prefs.edit().putInt("min_posts", count).apply()
    }

    fun getUnlockRequestTime(packageName: String): Long {
        return prefs.getLong("unlock_request_$packageName", 0L)
    }

    fun setUnlockRequestTime(packageName: String, time: Long) {
        prefs.edit().putLong("unlock_request_$packageName", time).apply()
    }

    fun clearUnlockRequest(packageName: String) {
        prefs.edit().remove("unlock_request_$packageName").apply()
    }
}
