package com.example.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.example.ai.BatteryTelemetry
import com.example.ai.ContactCandidate
import com.example.ai.YouTubeVideoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "PhoneAutomation"

sealed interface AutomationOutcome {
    data class Success(val message: String, val spokenSummary: String) : AutomationOutcome
    data class Failed(val message: String, val spokenSummary: String) : AutomationOutcome
}

class PhoneAutomationEngine(private val context: Context) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun hasReadContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCallPhonePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun findContacts(query: String): List<ContactCandidate> = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission() || query.isBlank()) return@withContext emptyList()

        val searchTerms = expandRelationshipSynonyms(query.trim().lowercase(Locale.ROOT))
        val results = mutableListOf<ContactCandidate>()
        val seenNumbers = mutableSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val number = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isEmpty() || number.isEmpty()) continue

                    val lowerName = name.lowercase(Locale.ROOT)
                    val matched = searchTerms.any { term ->
                        lowerName.contains(term) || term.contains(lowerName)
                    }
                    if (matched) {
                        val normalized = number.replace(Regex("[^+0-9]"), "")
                        if (seenNumbers.add("$name:$normalized")) {
                            val typeInt = cursor.getInt(typeIdx)
                            val label = ContactsContract.CommonDataKinds.Phone
                                .getTypeLabel(context.resources, typeInt, "Mobile")
                                .toString()
                            results.add(
                                ContactCandidate(
                                    id = cursor.getString(idIdx).orEmpty(),
                                    displayName = name,
                                    phoneNumber = number,
                                    label = label,
                                ),
                            )
                        }
                    }
                }
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed querying contacts", err)
        }

        results.take(8)
    }

    private fun expandRelationshipSynonyms(query: String): List<String> {
        val base = mutableSetOf(query)
        when {
            query in listOf("mummy", "mom", "maa", "ma", "mother", "ammi", "mata") -> {
                base.addAll(listOf("mummy", "mom", "maa", "ma", "mother", "ammi"))
            }
            query in listOf("papa", "dad", "father", "pita", "abbu") -> {
                base.addAll(listOf("papa", "dad", "father", "abbu"))
            }
            query in listOf("bhai", "bro", "brother") -> {
                base.addAll(listOf("bhai", "bro", "brother"))
            }
            query in listOf("dost", "friend", "bestie") -> {
                base.addAll(listOf("dost", "friend", "bestie"))
            }
        }
        return base.toList()
    }

    fun executeApprovedCall(contactName: String, rawPhoneNumber: String): AutomationOutcome {
        val cleanNumber = rawPhoneNumber.replace(Regex("[^+*#0-9]"), "")
        if (cleanNumber.isBlank()) {
            return AutomationOutcome.Failed(
                message = "Phone number invalid or empty.",
                spokenSummary = "Sir, valid phone number nahi mila.",
            )
        }

        val uri = "tel:$cleanNumber".toUri()
        val canCallDirectly = hasCallPhonePermission()
        val intent = Intent(if (canCallDirectly) Intent.ACTION_CALL else Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved == null) {
                return AutomationOutcome.Failed(
                    message = "No phone/dialer app available on this device.",
                    spokenSummary = "Sir, is device par phone dialer app available nahi hai.",
                )
            }
            context.startActivity(intent)
            if (canCallDirectly) {
                AutomationOutcome.Success(
                    message = "Call initiated to $contactName ($rawPhoneNumber)",
                    spokenSummary = "Calling $contactName now, sir.",
                )
            } else {
                AutomationOutcome.Success(
                    message = "Opened phone dialer for $contactName ($rawPhoneNumber)",
                    spokenSummary = "Sir, dialer open kar diya hai $contactName ke number ke saath — bas call button tap kijiye.",
                )
            }
        }.getOrElse { err ->
            Log.e(TAG, "Call failed", err)
            AutomationOutcome.Failed(
                message = "Could not place call: ${err.localizedMessage ?: "unknown error"}",
                spokenSummary = "Sir, call start karne mein issue aa gaya.",
            )
        }
    }

    fun openWhatsAppDraft(
        contactName: String,
        rawPhoneNumber: String,
        messageBody: String,
    ): AutomationOutcome {
        val digits = normalizeWhatsAppDigits(rawPhoneNumber)
        val encodedText = Uri.encode(messageBody)
        val whatsAppPkg = findInstalledPackage(listOf("com.whatsapp", "com.whatsapp.w4b"))

        if (digits.isNotBlank() && whatsAppPkg != null) {
            val deepLink = "https://api.whatsapp.com/send?phone=$digits&text=$encodedText".toUri()
            val intent = Intent(Intent.ACTION_VIEW, deepLink).apply {
                setPackage(whatsAppPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)

            if (started) {
                return AutomationOutcome.Success(
                    message = "WhatsApp chat opened for $contactName with draft ready.",
                    spokenSummary = "Sir, $contactName ka WhatsApp chat message ke saath open kar diya hai. Aap Send press kar sakte hain.",
                )
            }
        }

        if (whatsAppPkg != null) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, messageBody)
                setPackage(whatsAppPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(sendIntent)
                true
            }.getOrDefault(false)
            if (started) {
                return AutomationOutcome.Success(
                    message = "Opened WhatsApp share with prepared message.",
                    spokenSummary = "WhatsApp open ho gaya hai sir, contact select karke Send press kar dijiye.",
                )
            }
        }

        return AutomationOutcome.Failed(
            message = "WhatsApp is not installed on this device.",
            spokenSummary = "Sir, is device par WhatsApp install nahi mila.",
        )
    }

    private fun normalizeWhatsAppDigits(rawNumber: String): String {
        val digits = rawNumber.replace(Regex("[^0-9]"), "")
        return when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
    }

    fun openApp(appNameQuery: String): AutomationOutcome {
        val query = appNameQuery.trim().lowercase(Locale.ROOT)
        if (query.isBlank()) {
            return AutomationOutcome.Failed(
                message = "No application name specified.",
                spokenSummary = "Sir, kaunsa app open karna hai?",
            )
        }

        when {
            "camera" in query || "कैमरा" in query -> {
                val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return launchIntentWithFallback(
                    intent = camIntent,
                    successMsg = "Opened Camera",
                    spokenSuccess = "Camera open kar diya hai, sir.",
                    failMsg = "Camera app not available on this device.",
                    spokenFail = "Sir, camera app open nahi ho paya.",
                )
            }
            "setting" in query || "सेटिंग" in query -> {
                return openSettingsScreen("general")
            }
            "contact" in query -> {
                return openContacts()
            }
            "gallery" in query || "photo" in query || "गैलरी" in query -> {
                val photosPkg = findInstalledPackage(
                    listOf(
                        "com.google.android.apps.photos",
                        "com.sec.android.gallery3d",
                        "com.miui.gallery",
                    ),
                )
                if (photosPkg != null) {
                    val launch = context.packageManager.getLaunchIntentForPackage(photosPkg)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        return launchIntentWithFallback(
                            intent = launch,
                            successMsg = "Opened Gallery",
                            spokenSuccess = "Gallery open kar di hai, sir.",
                            failMsg = "Could not open Gallery.",
                            spokenFail = "Sir, gallery open nahi ho payi.",
                        )
                    }
                }
                val viewImages = Intent(Intent.ACTION_VIEW).apply {
                    type = "image/*"
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return launchIntentWithFallback(
                    intent = viewImages,
                    successMsg = "Opened Gallery viewer",
                    spokenSuccess = "Gallery open kar di hai, sir.",
                    failMsg = "No Gallery app found on this device.",
                    spokenFail = "Sir, is device par gallery app nahi mila.",
                )
            }
        }

        val knownPackage = when {
            "youtube" in query || "यूट्यूब" in query -> "com.google.android.youtube"
            "whatsapp" in query || "व्हाट्सएप" in query -> findInstalledPackage(listOf("com.whatsapp", "com.whatsapp.w4b"))
            "chrome" in query || "browser" in query -> findInstalledPackage(listOf("com.android.chrome", "org.mozilla.firefox"))
            else -> null
        }

        if (knownPackage != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(knownPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launchIntentWithFallback(
                    intent = launchIntent,
                    successMsg = "Opened $appNameQuery",
                    spokenSuccess = "Sure sir! Opening $appNameQuery.",
                    failMsg = "Failed to launch $appNameQuery.",
                    spokenFail = "Sir, $appNameQuery launch nahi ho paya.",
                )
            }
        }

        // Dynamic installed launcher lookup via Play-compliant <queries> MAIN/LAUNCHER intent
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installed = context.packageManager.queryIntentActivities(launcherIntent, 0)
        val matched = installed.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(context.packageManager).toString().lowercase(Locale.ROOT)
            label.contains(query) || query.contains(label)
        }
        if (matched != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(matched.activityInfo.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val appLabel = matched.loadLabel(context.packageManager).toString()
                return launchIntentWithFallback(
                    intent = launch,
                    successMsg = "Opened $appLabel",
                    spokenSuccess = "Sure sir! Opening $appLabel.",
                    failMsg = "Failed to launch $appLabel.",
                    spokenFail = "Sir, $appLabel open nahi ho paya.",
                )
            }
        }

        // Web fallback for YouTube or Chrome if app isn't installed (e.g. emulator)
        if ("youtube" in query || "यूट्यूब" in query) {
            val webIntent = Intent(Intent.ACTION_VIEW, "https://www.youtube.com".toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return launchIntentWithFallback(
                intent = webIntent,
                successMsg = "Opened YouTube in browser",
                spokenSuccess = "YouTube web version open kar diya hai, sir.",
                failMsg = "Neither YouTube app nor browser is available.",
                spokenFail = "Sir, YouTube open nahi ho paya.",
            )
        }

        return AutomationOutcome.Failed(
            message = "$appNameQuery is not installed on this device.",
            spokenSummary = "Sir, $appNameQuery is phone par install nahi mila.",
        )
    }

    suspend fun searchYouTubeVideos(query: String): List<YouTubeVideoResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = Uri.encode(query.trim())
        val url = "https://www.youtube.com/results?search_query=$encoded"

        runCatching {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                )
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val html = httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@runCatching emptyList()
            parseYouTubeInitialData(html)
        }.getOrElse { err ->
            Log.w(TAG, "YouTube HTML parse fallback triggered: ${err.message}")
            emptyList()
        }
    }

    private fun parseYouTubeInitialData(html: String): List<YouTubeVideoResult> {
        val marker = "var ytInitialData = "
        val startIdx = html.indexOf(marker)
        if (startIdx == -1) return emptyList()
        val jsonStart = startIdx + marker.length
        val endIdx = html.indexOf(";</script>", jsonStart).takeIf { it > jsonStart } ?: return emptyList()
        val root = JSONObject(html.substring(jsonStart, endIdx))

        val results = mutableListOf<YouTubeVideoResult>()
        collectVideoRenderers(root, results)
        return results.distinctBy { it.videoId }.take(8)
    }

    private fun collectVideoRenderers(node: Any?, out: MutableList<YouTubeVideoResult>) {
        if (out.size >= 12) return
        when (node) {
            is JSONObject -> {
                if (node.has("videoRenderer")) {
                    val vr = node.getJSONObject("videoRenderer")
                    val videoId = vr.optString("videoId").trim()
                    val title = extractRunsText(vr.optJSONObject("title"))
                    val channel = extractRunsText(vr.optJSONObject("ownerText"))
                        .ifBlank { extractRunsText(vr.optJSONObject("longBylineText")) }
                    val duration = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
                    if (videoId.isNotBlank() && title.isNotBlank()) {
                        out.add(
                            YouTubeVideoResult(
                                videoId = videoId,
                                title = title,
                                channelName = channel.ifBlank { "YouTube" },
                                durationLabel = duration.ifBlank { "VIDEO" },
                                thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                            ),
                        )
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    collectVideoRenderers(node.opt(key), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out)
                }
            }
        }
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    fun openYouTubeSearchExternal(query: String): AutomationOutcome {
        val url = "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
        val ytPkg = findInstalledPackage(listOf("com.google.android.youtube"))
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            if (ytPkg != null) setPackage(ytPkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentWithFallback(
            intent = intent,
            successMsg = "Opened YouTube search for '$query'",
            spokenSuccess = "YouTube par '$query' search open kar diya hai, sir.",
            failMsg = "Could not open YouTube search.",
            spokenFail = "Sir, YouTube search open nahi ho paya.",
        )
    }

    fun playYouTubeVideo(video: YouTubeVideoResult): AutomationOutcome {
        val ytPkg = findInstalledPackage(listOf("com.google.android.youtube"))
        val watchUri = "https://www.youtube.com/watch?v=${video.videoId}".toUri()
        val intent = Intent(Intent.ACTION_VIEW, watchUri).apply {
            if (ytPkg != null) setPackage(ytPkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentWithFallback(
            intent = intent,
            successMsg = "Playing '${video.title}' on YouTube",
            spokenSuccess = "Playing '${video.title}', sir!",
            failMsg = "Could not open YouTube video player.",
            spokenFail = "Sir, video play nahi ho paya.",
        )
    }

    fun setAlarm(hour: Int?, minute: Int?, label: String): AutomationOutcome {
        if (hour == null || minute == null) {
            return AutomationOutcome.Failed(
                message = "Alarm time missing. Specify hour and minute.",
                spokenSummary = "Sir, kis time ka alarm set karna hai?",
            )
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "GOJO Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val formattedTime = String.format(Locale.US, "%02d:%02d", hour, minute)
        return launchIntentWithFallback(
            intent = intent,
            successMsg = "Opened Clock to set alarm for $formattedTime",
            spokenSuccess = "Sir, $formattedTime ka alarm ready kar diya hai Clock app mein.",
            failMsg = "No Clock app supports setting alarms on this device.",
            spokenFail = "Sir, is device par alarm app available nahi mila.",
        )
    }

    fun openCalendarReminder(title: String): AutomationOutcome {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentWithFallback(
            intent = intent,
            successMsg = "Opened Calendar event for '$title'",
            spokenSuccess = "Calendar mein reminder open kar diya hai, sir.",
            failMsg = "No Calendar app installed.",
            spokenFail = "Sir, calendar app nahi mila, par reminder GOJO memory mein save ho gaya hai.",
        )
    }

    fun readBatteryTelemetry(): BatteryTelemetry {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pctFromIntent = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }
            ?: pctFromIntent.coerceIn(0, 100)

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Fast Charge"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Power"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
        return BatteryTelemetry(
            percentage = pct,
            isCharging = isCharging,
            chargeSource = source,
            temperatureCelsius = tempTenths / 10f,
        )
    }

    fun openContacts(): AutomationOutcome {
        val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentWithFallback(
            intent = intent,
            successMsg = "Opened Contacts",
            spokenSuccess = "Contacts open kar diye hain, sir.",
            failMsg = "Contacts app not available.",
            spokenFail = "Sir, contacts app open nahi ho paya.",
        )
    }

    fun readCurrentDateTime(): String {
        val now = Date()
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault())
        return "${timeFmt.format(now)} • ${dateFmt.format(now)}"
    }

    fun openSettingsScreen(target: String): AutomationOutcome {
        val action = when (target.lowercase(Locale.ROOT)) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "apps" -> Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val label = target.replaceFirstChar { it.uppercase() }
        return launchIntentWithFallback(
            intent = intent,
            successMsg = "Opened $label Settings",
            spokenSuccess = "$label settings open kar di hain, sir.",
            failMsg = "Could not open $label Settings.",
            spokenFail = "Sir, $label settings open nahi ho payin.",
        )
    }

    private fun findInstalledPackage(candidates: List<String>): String? {
        return candidates.firstOrNull { pkg ->
            runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
        }
    }

    private fun launchIntentWithFallback(
        intent: Intent,
        successMsg: String,
        spokenSuccess: String,
        failMsg: String,
        spokenFail: String,
    ): AutomationOutcome {
        return runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                AutomationOutcome.Success(message = successMsg, spokenSummary = spokenSuccess)
            } else {
                AutomationOutcome.Failed(message = failMsg, spokenSummary = spokenFail)
            }
        }.getOrElse { err ->
            Log.e(TAG, "Intent launch failed: $failMsg", err)
            AutomationOutcome.Failed(
                message = "$failMsg (${err.localizedMessage ?: "error"})",
                spokenSummary = spokenFail,
            )
        }
    }
}
