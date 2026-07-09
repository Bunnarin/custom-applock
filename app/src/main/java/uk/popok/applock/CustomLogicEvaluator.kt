package uk.popok.applock

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class CustomLogicResult(val shouldBlock: Boolean, val message: String)

class CustomLogicEvaluator {
    private val client = OkHttpClient()
    private val gson = Gson()

    suspend fun evaluate(repository: AppLockRepository): CustomLogicResult = withContext(Dispatchers.IO) {
        try {
            Log.d("CustomLogic", "Starting evaluation...")
            // Ensure we are getting the exact current time in UTC
            val now = ZonedDateTime.now(ZoneOffset.UTC)
            val currentHour = now.hour
            val currentDay = now.dayOfYear

            Log.d("CustomLogic", "Current UTC Time: $now")

            // Check if we already succeeded in this hour
            if (AppLockManager.isLogicCached(currentHour, currentDay)) {
                return@withContext CustomLogicResult(shouldBlock = false, message = "Task completed (cached).")
            }

            val minNumOfPostsSetting = repository.getMinPosts()
            
            // Start of hour for local comparison
            val startOfHour = now.withMinute(0).withSecond(0).withNano(0)

            // Format date for the API filter (YYYY-MM-DD)
            val startOfDayStr = now.format(DateTimeFormatter.ISO_LOCAL_DATE)

            val filter = "updatedOn > '$startOfDayStr' && AI_approved = false"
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
                val updatedOn = updatedOnStr?.let { dateStr ->
                    try {
                        // PocketBase: 2026-07-09 05:37:04.652Z -> 2026-07-09T05:37:04.652Z
                        val normalized = dateStr.trim().replace(" ", "T").replace("n", "")
                        ZonedDateTime.parse(normalized)
                    } catch (e: Exception) {
                        Log.e("CustomLogic", "Failed to parse date: $dateStr", e)
                        null
                    }
                }
                
                isApproved && updatedOn != null && updatedOn.isAfter(startOfHour)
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
            Log.e("CustomLogic", "Error in evaluate", e)
            CustomLogicResult(
                shouldBlock = true,
                message = "Error evaluating custom logic: ${e.message}"
            )
        }
    }
}
