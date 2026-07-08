package uk.popok.applock

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*

data class CustomLogicResult(val shouldBlock: Boolean, val message: String)

class CustomLogicEvaluator {
    private val client = OkHttpClient()
    private val gson = Gson()
    
    // Date format for UTC
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    
    // ISO 8601 format for parsing response
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    suspend fun evaluate(repository: AppLockRepository): CustomLogicResult = withContext(Dispatchers.IO) {
        try {
            Log.d("CustomLogic", "Starting evaluation...")
            val now = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            val currentHour = now.get(Calendar.HOUR_OF_DAY)
            val currentDay = now.get(Calendar.DAY_OF_YEAR)

            // Check if we already succeeded in this hour
            if (AppLockManager.isLogicCached(currentHour, currentDay)) {
                return@withContext CustomLogicResult(shouldBlock = false, message = "Task completed (cached).")
            }

            val minNumOfPostsSetting = repository.getMinPosts()
            
            // Start of hour for local comparison
            val startOfHour = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                time = now.time
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val startOfDayStr = dateFormat.format(now.time)

            val filter = "updatedOn > '$startOfDayStr' && AI_approved = false"
            // URLEncoder.encode uses '+' for spaces, but PocketBase requires '%20'.
            val encodedFilter = URLEncoder.encode(filter, "UTF-8").replace("+", "%20")
            
            val url = "https://pb.peacekhth.uk/api/collections/post/records?page=1&perPage=500&skipTotal=1&filter=$encodedFilter&sort=-updatedOn"
            
            Log.d("CustomLogic", "Request URL: $url")

            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()

            if (!response.isSuccessful) {
                Log.e("CustomLogic", "Response failed: ${response.code}")
                return@withContext CustomLogicResult(
                    shouldBlock = true,
                    message = "Failed to fetch task status. Status: ${response.code}"
                )
            }

            val body = response.body?.string() ?: return@withContext CustomLogicResult(
                shouldBlock = true,
                message = "Empty response body"
            )
            Log.d("CustomLogic", "Response Body: $body")
            
            val data = gson.fromJson(body, JsonObject::class.java)
            val items = data.getAsJsonArray("items")?.map { it.asJsonObject } ?: emptyList()

            val recentApprovedPosts = items.filter {
                val isApproved = it.get("approved")?.asBoolean == true
                val updatedOnStr = it.get("updatedOn")?.asString
                val updatedOn = updatedOnStr?.let { 
                    try {
                        // PocketBase dates often use a space instead of 'T'.
                        // We normalize it to 'T' to match our ISO 8601 parser.
                        // We also trim and remove any unexpected characters like 'n' if they appear.
                        val normalized = it.trim().replace(" ", "T").replace("n", "")
                        isoFormat.parse(normalized)
                    } catch (e: Exception) {
                        Log.e("CustomLogic", "Failed to parse date: $it", e)
                        null
                    }
                }
                
                isApproved && updatedOn != null && updatedOn.after(startOfHour.time)
            }

            val todayUnapprovedPosts = items.filter {
                it.get("approved")?.asBoolean == false
            }

            val minNumOfPosts = minOf(minNumOfPostsSetting, todayUnapprovedPosts.size)

            if (recentApprovedPosts.size >= minNumOfPosts) {
                AppLockManager.setLogicSuccess(currentHour, currentDay)
                CustomLogicResult(shouldBlock = false, message = "Task completed.")
            } else {
                val needed = minNumOfPosts - recentApprovedPosts.size
                CustomLogicResult(
                    shouldBlock = true,
                    message = "You need to approve $needed more posts."
                )
            }
        } catch (e: Exception) {
            CustomLogicResult(
                shouldBlock = true,
                message = "Error evaluating custom logic: ${e.message}"
            )
        }
    }
}
