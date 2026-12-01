package com.dhurbolab.wastaget.ai

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.dhurbolab.wastaget.BuildConfig
import com.dhurbolab.wastaget.overlay.InterventionStickerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

/**
 * OpenRouterAiService
 *
 * Internal AI engine that securely connects to OpenRouter's best free models
 * to deliver a unique, deeply motivational reminder about the value of life and time
 * in either English ("en") or Bengali ("bn").
 */
class OpenRouterAiService private constructor(private val context: Context) {

    companion object {
        private const val TAG = "OpenRouterAiService"
        private const val PREFS_NAME = "wastaget_ai_prefs"
        private const val KEY_STICKER_LANGUAGE = "sticker_language"

        // Loaded from local.properties via BuildConfig (never committed to GitHub)
        private val INTERNAL_API_KEY: String
            get() = BuildConfig.OPENROUTER_API_KEY

        // Ranked best free OpenRouter models (tested for English & Bengali motivational fluency)
        private val BEST_FREE_MODELS = listOf(
            "baidu/ernie-5.5-flash-preview:free",
            "recursive/flint-v1.0:free",
            "nvidia/nemotron-3.5-lightning:free",
            "particle-ai/particle-1:free",
            "google/gemma-4-31b-it:free"
        )

        private val MOTIVATIONAL_ANGLES = listOf(
            "Remind them gently yet powerfully that hours spent scrolling are pieces of their one precious life that will never return.",
            "Inspire them to realize their true potential and goals are waiting outside the screen while time quietly slips away.",
            "Contrast trading irreplaceable hours of youth and energy for fleeting, forgettable short videos.",
            "Speak from the heart like a trusted mentor: urge them to value every remaining hour of today and reclaim their focus.",
            "Focus on regret-free living: tonight they will wish they had invested this time into themselves, their health, or their dreams.",
            "Highlight how precious time is: money can be earned back, but lost hours from our life are gone forever."
        )

        @Volatile
        private var instance: OpenRouterAiService? = null

        fun getInstance(context: Context): OpenRouterAiService {
            return instance ?: synchronized(this) {
                instance ?: OpenRouterAiService(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Keep track of recent quotes so we never repeat the same motivational message back-to-back
    private val recentQuotes = ArrayDeque<String>()

    var stickerLanguage: String
        get() = prefs.getString(KEY_STICKER_LANGUAGE, "en") ?: "en"
        set(value) {
            val lang = if (value == "bn") "bn" else "en"
            prefs.edit().putString(KEY_STICKER_LANGUAGE, lang).apply()
        }

    // Internal-only settings (kept active cleanly in background)
    val isRandomTriggerEnabled: Boolean = true

    /**
     * Generates a unique, deeply motivational quote tailored to the user's EXACT stats
     * and chosen sticker language ("en" or "bn").
     */
    fun getRealityCheckMessage(
        level: InterventionStickerView.StageLevel,
        reelsCount: Int,
        timeMs: Long,
        onResult: (String) -> Unit
    ) {
        val lang = stickerLanguage

        CoroutineScope(Dispatchers.IO).launch {
            val liveMsg = queryBestFreeAi(level, reelsCount, timeMs, lang)
            val finalMsg = if (!liveMsg.isNullOrBlank() && !recentQuotes.contains(liveMsg)) {
                liveMsg
            } else {
                pickUniqueFallbackQuote(level, reelsCount, timeMs, lang)
            }

            recordShownQuote(finalMsg)

            withContext(Dispatchers.Main) {
                onResult(finalMsg)
            }
        }
    }

    private fun recordShownQuote(quote: String) {
        synchronized(recentQuotes) {
            recentQuotes.addLast(quote)
            while (recentQuotes.size > 12) {
                recentQuotes.removeFirst()
            }
        }
    }

    private fun queryBestFreeAi(
        level: InterventionStickerView.StageLevel,
        reelsCount: Int,
        timeMs: Long,
        lang: String
    ): String? {
        val totalMinutes = (timeMs / 60000).toInt().coerceAtLeast(0)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60

        val angle = MOTIVATIONAL_ANGLES[Random.nextInt(MOTIVATIONAL_ANGLES.size)]
        val avoidList = synchronized(recentQuotes) {
            if (recentQuotes.isEmpty()) "" else " Never repeat these recent quotes: ${recentQuotes.takeLast(4).joinToString(" | ")}."
        }

        val tone = when (level) {
            InterventionStickerView.StageLevel.GENTLE -> "warm, heartfelt, and motivating"
            InterventionStickerView.StageLevel.WARNING -> "deeply moving, honest, and inspiring"
            InterventionStickerView.StageLevel.CRITICAL -> "urgent, emotional, and deeply motivating"
        }

        val prompt = if (lang == "bn") {
            val timeDescBn = when {
                hours > 0 && mins > 0 -> "${toBengaliDigits(hours)} ঘণ্টা ${toBengaliDigits(mins)} মিনিট"
                hours > 0 -> "${toBengaliDigits(hours)} ঘণ্টা"
                else -> "${toBengaliDigits(mins)} মিনিট"
            }
            val reelsBn = toBengaliDigits(reelsCount)
            "You are a deeply inspiring life mentor. Write 1 unique, $tone motivational sentence in natural Bengali (14-20 words) reminding the user that they have already lost $timeDescBn ($reelsBn videos) today, time is slipping away from their precious life, and they must value their time and focus on what truly matters. Theme: $angle Use ONLY these exact stats ($timeDescBn / $reelsBn) or no numbers at all—never invent other numbers.$avoidList Output ONLY the single Bengali sentence with no quotes or extra text."
        } else {
            val timeDescEn = when {
                hours > 0 && mins > 0 -> "$hours hours and $mins minutes"
                hours > 0 -> "$hours hours"
                else -> "$mins minutes"
            }
            "You are a deeply inspiring life mentor. Write 1 unique, $tone motivational sentence in natural English (14-20 words) reminding the user that they have already lost $timeDescEn ($reelsCount videos) today, time is slipping away from their precious life, and they must value their time and invest it in their future. Theme: $angle Use ONLY these exact stats ($timeDescEn / $reelsCount) or no numbers at all—never invent other numbers.$avoidList Output ONLY the single English sentence with no quotes or extra text."
        }

        for (model in BEST_FREE_MODELS) {
            try {
                val raw = callOpenRouterEndpoint(model, prompt)
                if (!raw.isNullOrBlank()) {
                    val clean = cleanAiResponse(raw)
                    if (isValidQuoteForLanguage(clean, lang)) {
                        Log.i(TAG, "Generated unique $lang motivational quote ($model): $clean")
                        return clean
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Model $model failed: ${e.message}")
            }
        }
        return null
    }

    private fun callOpenRouterEndpoint(model: String, prompt: String): String? {
        val apiKey = INTERNAL_API_KEY.trim()
        if (apiKey.isEmpty()) return null

        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Authorization", "Bearer $apiKey")
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("HTTP-Referer", "https://dhurbolab.com")
        conn.setRequestProperty("X-Title", "WastageT Mindfulness")
        conn.connectTimeout = 2800
        conn.readTimeout = 4000
        conn.doOutput = true

        val requestBody = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            // Low reasoning effort + generous max_tokens prevents reasoning models from returning empty content
            put("reasoning", JSONObject().apply { put("effort", "low") })
            put("max_tokens", 900)
            put("temperature", 0.92)
        }

        OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
            writer.write(requestBody.toString())
            writer.flush()
        }

        if (conn.responseCode in 200..299) {
            val responseText = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
            val json = JSONObject(responseText)
            val choices = json.optJSONArray("choices") ?: return null
            if (choices.length() > 0) {
                val msg = choices.getJSONObject(0).optJSONObject("message") ?: return null
                val content = msg.optString("content", "")
                if (content.isNotBlank()) return content
            }
        } else {
            val errText = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            Log.w(TAG, "OpenRouter HTTP ${conn.responseCode} on $model: $errText")
        }
        return null
    }

    private fun cleanAiResponse(raw: String): String {
        return raw.replace("\"", "")
            .replace("“", "")
            .replace("”", "")
            .replace("'", "")
            .replace("*", "")
            .replace("#", "")
            .replace("`", "")
            .lines()
            .firstOrNull { it.isNotBlank() }
            ?.trim() ?: raw.trim()
    }

    private fun isValidQuoteForLanguage(text: String, lang: String): Boolean {
        if (text.length < 15 || text.length > 220) return false
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        return if (lang == "bn") hasBengali else !hasBengali
    }

    private fun pickUniqueFallbackQuote(
        level: InterventionStickerView.StageLevel,
        reelsCount: Int,
        timeMs: Long,
        lang: String
    ): String {
        val totalMinutes = (timeMs / 60000).toInt().coerceAtLeast(0)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60

        val pool = if (lang == "bn") {
            val timeBn = when {
                hours > 0 && mins > 0 -> "${toBengaliDigits(hours)} ঘণ্টা ${toBengaliDigits(mins)} মিনিট"
                hours > 0 -> "${toBengaliDigits(hours)} ঘণ্টা"
                else -> "${toBengaliDigits(mins)} মিনিট"
            }
            val reelsBn = toBengaliDigits(reelsCount)
            when (level) {
                InterventionStickerView.StageLevel.GENTLE -> listOf(
                    "আপনার জীবন থেকে ইতিমধ্যেই $timeBn হারিয়ে গেছে—এখনই থামুন, বাকি সময়টা নিজের স্বপ্নের জন্য রাখুন।",
                    "$reelsBn টি রিলস দেখতে গিয়ে $timeBn চলে গেল; সময় একবার চলে গেলে আর ফিরে আসে না, সময়ের মূল্য দিন।",
                    "এই $timeBn কিন্তু আপনার জীবনেরই অংশ ছিল—অ্যালগরিদমকে নয়, নিজের ভবিষ্যৎকে সময় দিন।",
                    "একটু থামুন! যে $timeBn স্ক্রিনে হারালেন, সেই সময়টা নিজেকে গড়ার কাজে লাগালে কেমন হতো?",
                    "টাকা হারানো ফিরে পাওয়া যায়, কিন্তু চলে যাওয়া $timeBn আর ফিরবে না—এখনই ফোন রাখুন।"
                )
                InterventionStickerView.StageLevel.WARNING -> listOf(
                    "আজকে $timeBn এবং $reelsBn টি ভিডিওর পেছনে জীবনের মূল্যবান সময় নষ্ট হয়েছে—এখনই নিজেকে সামলান!",
                    "আপনি কি বুঝতে পারছেন? $timeBn আপনার জীবন থেকে চিরতরে কমে গেল, কিন্তু নিজের লক্ষ্য এখনও বাকি!",
                    "অন্যের জীবনের $reelsBn টি ভিডিও দেখে নিজের $timeBn নষ্ট করবেন না—নিজের গল্প নিজে তৈরি করুন।",
                    "সময় কারো জন্য থেমে থাকে না; $timeBn চলে গেছে, অন্তত আজকের বাকি দিনটা নষ্ট হতে দেবেন না।",
                    "দিনশেষে এই $timeBn সময় অপচয়ের আফসোস যেন না থাকে—এখনই স্ক্রোলিং বন্ধ করে কাজে ফিরুন।"
                )
                InterventionStickerView.StageLevel.CRITICAL -> listOf(
                    "নিজের সাথে সৎ হোন—আজকের $timeBn আর $reelsBn টি রিলস আপনার জীবনের বড় একটা অংশ কেড়ে নিল, এখনই থামুন!",
                    "জীবনটা ছোট, অথচ $timeBn চলে গেল স্ক্রিনের পেছনে! নিজের স্বপ্নগুলোর জন্য অন্তত এখনই উঠে দাঁড়ান।",
                    "আপনার সেরা শক্তি আর $timeBn সময় অ্যালগরিদম খেয়ে নিচ্ছে—সময়ের মূল্য না বুঝলে জীবন আফসোসে ভরবে!",
                    "হাতের ফোনটা রাখুন! চলে যাওয়া $timeBn ফিরবে না, কিন্তু এখন থামলে বাকি দিনটা এখনো আপনার হাতে আছে।",
                    "$reelsBn টি ভিডিও কিছুই দেবে না, কিন্তু এই $timeBn কাজে লাগালে আপনার ভবিষ্যৎ বদলে যেতে পারত—এখনই ফিরে আসুন!"
                )
            }
        } else {
            val timeEn = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
            when (level) {
                InterventionStickerView.StageLevel.GENTLE -> listOf(
                    "You just traded $timeEn of your one irreplaceable life for $reelsCount fleeting clips—reclaim your focus now.",
                    "$timeEn has slipped away forever; value your time today before scrolling steals the rest of it.",
                    "Money can be earned back, but the $timeEn you just spent scrolling will never return—choose your goals.",
                    "Pause for a second: the $timeEn you gave to the feed belonged to your dreams and real growth.",
                    "Your future is built in the minutes you protect—don't let another $timeEn vanish into endless reels."
                )
                InterventionStickerView.StageLevel.WARNING -> listOf(
                    "$timeEn and $reelsCount videos are gone from your life today—value your time and step away right now.",
                    "While you watched $reelsCount strangers' moments for $timeEn, your own goals waited untouched.",
                    "Life doesn't pause while you scroll; you've already lost $timeEn—invest the rest of today in yourself.",
                    "Stop trading priceless hours of your youth for empty entertainment—$timeEn is enough, close the app.",
                    "Tonight you won't wish you watched more reels, you'll wish you valued your $timeEn differently."
                )
                InterventionStickerView.StageLevel.CRITICAL -> listOf(
                    "Be honest with yourself: $timeEn and $reelsCount reels just slipped out of your life forever—reclaim your day NOW!",
                    "Your time is worth far more than $reelsCount short clips; $timeEn is already lost, save what remains of today!",
                    "The clock is ticking on your real ambitions while $timeEn burned on a screen—put the phone down and rise up.",
                    "You can't rewind $timeEn of your life, but stopping right this second puts you back in control of your future.",
                    "Protect your mind and your mission—you've given $timeEn to the algorithm, now give your best hours to yourself!"
                )
            }
        }

        val unseen = pool.filter { !recentQuotes.contains(it) }
        return if (unseen.isNotEmpty()) unseen[Random.nextInt(unseen.size)] else pool[Random.nextInt(pool.size)]
    }

    private fun toBengaliDigits(num: Int): String {
        val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        return num.toString().map { ch ->
            if (ch in '0'..'9') bnDigits[ch - '0'] else ch
        }.joinToString("")
    }
}
