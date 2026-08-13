package com.haven.app.llm.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import com.haven.app.llm.Tool
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject

/**
 * Tier 1 device control — fires standard Android Intents rather than simulating taps.
 * Only covers actions Android has an official Intent for (call/text/alarm/timer/app-launch/
 * web-search); anything requiring control of an arbitrary app's UI is out of scope (Tier 2,
 * see Gemma 4 & Jarvis Vision doc). Calls open the dialer rather than auto-dialing — the user
 * still has to tap "call" — so this never takes an irreversible action without confirmation.
 */
class DeviceTools @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        val tools: List<Tool> = listOf(
            Tool(
                name = "open_app",
                description = "Open an installed app by its display name",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "app_name" to mapOf("type" to "string", "description" to "The app's display name, e.g. 'Spotify'")
                    ),
                    "required" to listOf("app_name")
                )
            ),
            Tool(
                name = "call_number",
                description = "Open the dialer pre-filled with a phone number (user still taps call)",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "number" to mapOf("type" to "string", "description" to "Phone number to dial")
                    ),
                    "required" to listOf("number")
                )
            ),
            Tool(
                name = "send_text",
                description = "Open the messaging app pre-filled with a recipient and message (user still taps send)",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "number" to mapOf("type" to "string", "description" to "Recipient phone number"),
                        "message" to mapOf("type" to "string", "description" to "Message text")
                    ),
                    "required" to listOf("number", "message")
                )
            ),
            Tool(
                name = "set_alarm",
                description = "Set an alarm",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "hour" to mapOf("type" to "integer", "description" to "Hour, 0-23"),
                        "minute" to mapOf("type" to "integer", "description" to "Minute, 0-59"),
                        "label" to mapOf("type" to "string", "description" to "Optional alarm label")
                    ),
                    "required" to listOf("hour", "minute")
                )
            ),
            Tool(
                name = "set_timer",
                description = "Set a countdown timer",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "seconds" to mapOf("type" to "integer", "description" to "Duration in seconds"),
                        "label" to mapOf("type" to "string", "description" to "Optional timer label")
                    ),
                    "required" to listOf("seconds")
                )
            ),
            Tool(
                name = "search_web",
                description = "Open a web search for a query",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "query" to mapOf("type" to "string", "description" to "Search query")
                    ),
                    "required" to listOf("query")
                )
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String {
        val args = JSONObject(argumentsJson)
        return try {
            when (functionName) {
                "open_app" -> openApp(args.getString("app_name"))
                "call_number" -> {
                    launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${args.getString("number")}")))
                    ok()
                }
                "send_text" -> {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${args.getString("number")}"))
                        .putExtra("sms_body", args.getString("message"))
                    launch(intent)
                    ok()
                }
                "set_alarm" -> {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, args.getInt("hour"))
                        .putExtra(AlarmClock.EXTRA_MINUTES, args.getInt("minute"))
                    args.optString("label", "").ifBlank { null }?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                    launch(intent)
                    ok()
                }
                "set_timer" -> {
                    val intent = Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH, args.getInt("seconds"))
                    args.optString("label", "").ifBlank { null }?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
                    launch(intent)
                    ok()
                }
                "search_web" -> {
                    launch(Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", args.getString("query")))
                    ok()
                }
                else -> JSONObject().put("error", "unknown tool: $functionName").toString()
            }
        } catch (e: ActivityNotFoundException) {
            JSONObject().put("error", "No app available to handle this action").toString()
        }
    }

    private fun openApp(appName: String): String {
        val packageManager = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .firstOrNull { it.loadLabel(packageManager).toString().equals(appName, ignoreCase = true) }
            ?: packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                .firstOrNull { it.loadLabel(packageManager).toString().contains(appName, ignoreCase = true) }

        val launchIntent = match?.activityInfo?.packageName?.let { packageManager.getLaunchIntentForPackage(it) }
            ?: return JSONObject().put("error", "No installed app found matching '$appName'").toString()

        launch(launchIntent)
        return ok()
    }

    private fun launch(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun ok(): String = JSONObject().put("status", "opened").toString()
}
