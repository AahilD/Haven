package com.haven.app.llm.tools

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.haven.app.llm.Tool
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject

/**
 * Tier 1 device control — fires standard Android Intents rather than simulating taps.
 * Only covers actions Android has an official Intent for (call/text/alarm/timer/app-launch/
 * media control); anything requiring control of an arbitrary app's UI is out of scope (Tier 2,
 * see Gemma 4 & Jarvis Vision doc). Calls open the dialer rather than auto-dialing — the user
 * still has to tap "call" — so this never takes an irreversible action without confirmation.
 * No web-search tool: on-device Gemma 4 E2B repeatedly called it instead of just answering
 * knowledge questions directly, even with hard prompt/tool-description steering — removed
 * rather than keep fighting it.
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
                description = "Open the dialer pre-filled with a phone number or saved contact (user still taps call)",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "number" to mapOf("type" to "string", "description" to "Phone number to dial"),
                        "contact_name" to mapOf("type" to "string", "description" to "Name of a saved contact to look up, if a number wasn't given directly")
                    ),
                    "required" to emptyList<String>()
                )
            ),
            Tool(
                name = "send_text",
                description = "Open the messaging app pre-filled with a recipient and message (user still taps send). " +
                    "Give either a phone number or a saved contact's name — if only a name is known, pass it as contact_name.",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "number" to mapOf("type" to "string", "description" to "Recipient phone number"),
                        "contact_name" to mapOf("type" to "string", "description" to "Name of a saved contact to look up, if a number wasn't given directly"),
                        "message" to mapOf("type" to "string", "description" to "Message text")
                    ),
                    "required" to listOf("message")
                )
            ),
            Tool(
                name = "media_control",
                description = "Control whatever media is currently playing on the device",
                parameters = mapOf(
                    "type" to "object",
                    "properties" to mapOf(
                        "action" to mapOf(
                            "type" to "string",
                            "description" to "One of: play, pause, play_pause, next, previous, stop"
                        )
                    ),
                    "required" to listOf("action")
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
            )
        )
    }

    suspend fun handle(functionName: String, argumentsJson: String): String {
        val args = JSONObject(argumentsJson)
        return try {
            when (functionName) {
                "open_app" -> openApp(args.getString("app_name"))
                "call_number" -> {
                    when (val resolved = resolveNumber(args)) {
                        is Resolved.Number -> {
                            launch(Intent(Intent.ACTION_DIAL, "tel:${resolved.number}".toUri()))
                            ok()
                        }
                        is Resolved.Error -> resolved.toJson()
                    }
                }
                "send_text" -> {
                    val message = args.optString("message", "")
                    if (message.isBlank()) return JSONObject().put("error", "message is required").toString()
                    when (val resolved = resolveNumber(args)) {
                        is Resolved.Number -> {
                            val intent = Intent(Intent.ACTION_SENDTO, "smsto:${resolved.number}".toUri())
                                .putExtra("sms_body", message)
                            launch(intent)
                            ok()
                        }
                        is Resolved.Error -> resolved.toJson()
                    }
                }
                "media_control" -> mediaControl(args.getString("action"))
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

    private sealed interface Resolved {
        data class Number(val number: String) : Resolved
        data class Error(val message: String) : Resolved {
            fun toJson(): String = JSONObject().put("error", message).toString()
        }
    }

    private fun resolveNumber(args: JSONObject): Resolved {
        val number = args.optString("number", "").trim()
        if (number.isNotBlank()) return Resolved.Number(number)

        val contactName = args.optString("contact_name", "").trim()
        if (contactName.isBlank()) return Resolved.Error("Provide either a phone number or a contact name")

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return Resolved.Error(
                "I need Contacts permission to look up '$contactName'. Enable it in Settings → Assistant → Device Control, then try again."
            )
        }

        return findPhoneNumber(contactName)?.let { Resolved.Number(it) }
            ?: Resolved.Error("No contact found matching '$contactName'. Try giving me the phone number directly.")
    }

    private fun findPhoneNumber(contactName: String): String? {
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$contactName%")
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
            }
        }
        return null
    }

    private fun mediaControl(action: String): String {
        val keyCode = when (action.lowercase()) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play_pause", "toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> null
        } ?: return JSONObject().put("error", "unknown media action: $action").toString()

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        return ok()
    }
}
