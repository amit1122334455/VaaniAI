package com.vaani.assistant.data.ai

import com.vaani.assistant.accessibility.VaaniAccessibilityService
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.data.model.PhoneEngineMode
import com.vaani.assistant.data.model.ToolActionRecord
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.storage.ActionTraceStore
import com.vaani.assistant.data.storage.AppPreferences
import com.vaani.assistant.data.storage.MemoryStore
import com.vaani.assistant.tools.MorningBriefParser
import com.vaani.assistant.tools.MorningBriefProvider
import com.vaani.assistant.tools.OfflineCommandRouter
import com.vaani.assistant.tools.PhoneToolExecutor
import com.vaani.assistant.tools.PrivacyScrubber
import com.vaani.assistant.tools.ToolRegistry
import com.vaani.assistant.voice.EmotionParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AgentResponse(
    val reply: String,
    val actions: List<ToolActionRecord> = emptyList(),
    val emotion: AvatarEmotion = AvatarEmotion.HAPPY,
    val pendingConfirmation: PendingConfirmation? = null,
    val isOffline: Boolean = false,
    val isError: Boolean = false,
    val shortErrorLabel: String? = null
)

class AgentOrchestrator(
    private val preferences: AppPreferences,
    private val memoryStore: MemoryStore,
    private val toolExecutor: PhoneToolExecutor,
    private val traceStore: ActionTraceStore? = null,
    private val morningBriefProvider: MorningBriefProvider? = null
) {
    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val providerCooldownUntilMs = java.util.concurrent.ConcurrentHashMap<AiProvider, Long>()
    private val retiredModels = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var lastFastestProvider: AiProvider? = null

    private fun isOnCooldown(p: AiProvider): Boolean =
        System.currentTimeMillis() < (providerCooldownUntilMs[p] ?: 0L)

    private fun markCooldown(p: AiProvider, durationMs: Long = 45_000L) {
        providerCooldownUntilMs[p] = System.currentTimeMillis() + durationMs
    }

    suspend fun processMessage(
        userText: String,
        history: List<ChatMessage>,
        onStepUpdate: ((String) -> Unit)? = null,
        quietMode: Boolean = false
    ): AgentResponse = withContext(Dispatchers.IO) {
        val cleanInput = userText.trim()
        if (cleanInput.isEmpty()) {
            return@withContext AgentResponse("Boliye, main sun raha hoon.")
        }

        // Zero-API Morning Brief (Open-Meteo weather + top 3 India news + low battery alert!)
        if (morningBriefProvider != null && MorningBriefParser.isMorningBriefRequest(cleanInput)) {
            val t0 = System.nanoTime()
            val briefText = morningBriefProvider.generateBrief(cleanInput)
            val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
            traceStore?.record(
                providerLabel = "No-Key Brief",
                toolName = "morning_brief",
                argsJson = JSONObject().put("city", preferences.morningBriefCity.ifBlank { "unset" }).toString(),
                latencyMs = elapsedMs,
                success = true,
                detail = briefText.take(120)
            )
            return@withContext AgentResponse(
                reply = briefText,
                actions = listOf(
                    ToolActionRecord(
                        toolName = "morning_brief",
                        label = "Morning Brief",
                        success = true,
                        detail = preferences.morningBriefCity.ifBlank { "India headlines" }
                    )
                ),
                emotion = AvatarEmotion.HAPPY,
                isOffline = false
            )
        }

        // Fast-path: instant (<40ms) execution for obvious phone & screen commands even when online!
        if (preferences.offlineFirstMode) {
            val fastStartNs = System.nanoTime()
            val fastMatch = OfflineCommandRouter.tryHandle(cleanInput, toolExecutor)
            if (fastMatch != null) {
                val elapsedMs = ((System.nanoTime() - fastStartNs) / 1_000_000L).coerceAtLeast(0L)
                fastMatch.actions.forEach { act ->
                    traceStore?.record(
                        providerLabel = "Fast-Path",
                        toolName = act.toolName,
                        argsJson = JSONObject().put("input", cleanInput.take(80)).toString(),
                        latencyMs = elapsedMs,
                        success = act.success,
                        detail = act.detail
                    )
                }
                return@withContext AgentResponse(
                    reply = if (quietMode && !fastMatch.speakReply) "Done" else fastMatch.reply,
                    actions = fastMatch.actions,
                    emotion = AvatarEmotion.HAPPY,
                    isOffline = false
                )
            }
        }

        // If the selected provider tab has no API key, automatically fall back to ANY ready key in the pool!
        val activeHasKey = preferences.hasActiveApiKey
        val safeInput = if (preferences.privacyShieldEnabled) PrivacyScrubber.scrub(cleanInput) else cleanInput
        if (!activeHasKey) {
            if (preferences.readyPoolCount() > 0) {
                val pooled = tryCrossProviderFallback(preferences.provider, safeInput, history, onStepUpdate, quietMode)
                if (pooled != null) {
                    val parsedPooled = EmotionParser.parse(pooled.reply)
                    return@withContext pooled.copy(reply = parsedPooled.cleanText, emotion = parsedPooled.emotion)
                }
            }
            return@withContext AgentResponse(
                reply = "API key set nahi hai. Basic offline commands abhi bhi chalenge! Full AI ke liye Studio → AI mein key daalo.",
                isOffline = true,
                isError = true,
                shortErrorLabel = "No API Key"
            )
        }

        val provider = preferences.provider
        val apiKey = preferences.activeApiKey
        val model = preferences.activeModel

        val result = try {
            val lowCmd = safeInput.lowercase()
            val isComplexAgentTask = listOf(
                " aur ", " और ", " and ", " then ", " फिर ", " phir ", " search bar",
                " सर्च बार", "bhejo", "भेजो", "comment", "कमेंट", "screen", "स्क्रीन",
                "dekh", "देख", "likho", "लिखो", "type", "टाइप", "select", "click", "tap"
            ).any { lowCmd.contains(it) } || safeInput.length > 60

            val groqKey = preferences.getApiKey(AiProvider.GROQ)
            val geminiKey = preferences.getApiKey(AiProvider.GEMINI)
            val geminiOnCooldown = isOnCooldown(AiProvider.GEMINI)

            // Dual-Brain Orchestrator:
            //   • Fast Brain (Groq LPU / Cerebras) handles simple requests in <0.5s
            //   • Smart/Vision Brain (Gemini / OpenRouter) handles multi-step & Set-of-Marks screenshots!
            val fastReadyGroq = groqKey.isNotBlank() && !isOnCooldown(AiProvider.GROQ)
            val useFastGroq = preferences.dualBrainMode && !isComplexAgentTask && fastReadyGroq &&
                provider != AiProvider.OPENROUTER && provider != AiProvider.CEREBRAS && provider != AiProvider.DEEPSEEK
            val useSmartGemini = preferences.dualBrainMode && isComplexAgentTask && geminiKey.isNotBlank() && !geminiOnCooldown && provider == AiProvider.GROQ

            when {
                useFastGroq -> {
                    emitStep(onStepUpdate, "Fast brain (Groq)…")
                    runGroqWithFallback(safeInput, history, groqKey, preferences.getModel(AiProvider.GROQ), onStepUpdate, quietMode)
                }
                useSmartGemini -> {
                    emitStep(onStepUpdate, "Smart vision brain…")
                    runGeminiWithFallback(safeInput, history, geminiKey, preferences.getModel(AiProvider.GEMINI), onStepUpdate, quietMode)
                }
                provider == AiProvider.GEMINI && geminiOnCooldown -> {
                    tryCrossProviderFallback(AiProvider.GEMINI, safeInput, history, onStepUpdate, quietMode)
                        ?: runGeminiWithFallback(safeInput, history, apiKey, model, onStepUpdate, quietMode)
                }
                provider == AiProvider.GEMINI -> runGeminiWithFallback(safeInput, history, apiKey, model, onStepUpdate, quietMode)
                provider == AiProvider.GROQ -> runGroqWithFallback(safeInput, history, apiKey, model, onStepUpdate, quietMode)
                provider == AiProvider.OPENROUTER -> runOpenRouterWithFallback(safeInput, history, apiKey, model, onStepUpdate, quietMode)
                provider == AiProvider.ANTHROPIC -> runAnthropicLoop(safeInput, history, apiKey, model, onStepUpdate, quietMode)
                else -> runOpenAiLoop(provider, safeInput, history, apiKey, model, onStepUpdate, quietMode)
            }
        } catch (e: IOException) {
            traceStore?.record(
                providerLabel = preferences.provider.displayName,
                toolName = "network_error",
                argsJson = JSONObject().put("model", preferences.activeModel).toString(),
                latencyMs = 0L,
                success = false,
                detail = "${e.javaClass.simpleName}: ${e.message.orEmpty()}".take(160)
            )
            val offline = OfflineCommandRouter.tryHandle(cleanInput, toolExecutor)
            if (offline != null) {
                AgentResponse(
                    reply = if (quietMode && !offline.speakReply) "Done" else offline.reply,
                    actions = offline.actions,
                    emotion = AvatarEmotion.HAPPY,
                    isOffline = true
                )
            } else {
                AgentResponse(
                    reply = "Internet slow ya band hai. Basic phone commands abhi bhi chalenge.",
                    emotion = AvatarEmotion.SAD,
                    isOffline = true,
                    isError = true,
                    shortErrorLabel = "No Internet"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (lastFastestProvider == provider) lastFastestProvider = null
            // Automatic cross-provider failover if active provider failed & user saved another key!
            val backupFailures = mutableListOf<String>()
            val backupRes = tryCrossProviderFallback(provider, safeInput, history, onStepUpdate, quietMode, backupFailures)
            if (backupRes != null) {
                backupRes
            } else {
                val rawMsg = e.message ?: "API error"
                val msg = ApiKeyValidator.formatAuthErrorMessage(provider, rawMsg)
                traceStore?.record(
                    providerLabel = provider.displayName,
                    toolName = "api_error",
                    argsJson = JSONObject().put("model", model).toString(),
                    latencyMs = 0L,
                    success = false,
                    detail = msg.take(160)
                )
                val shortLabel = when {
                    rawMsg.contains("429") || rawMsg.contains("quota", true) || rawMsg.contains("rate", true) -> "Rate limit (429)"
                    rawMsg.contains("402") -> "Balance/Credit needed (402)"
                    rawMsg.contains("401") || rawMsg.contains("403") || rawMsg.contains("API key", true) -> "Invalid API key"
                    rawMsg.contains("404") || rawMsg.contains("not found", true) -> "Model not found"
                    rawMsg.contains("503") || rawMsg.contains("500") || rawMsg.contains("overload", true) -> "Server busy"
                    else -> "API error"
                }
                val backupNote = if (backupFailures.isNotEmpty()) {
                    "\nBackup bhi fail: ${backupFailures.joinToString(", ")}"
                } else ""
                AgentResponse(
                    reply = "$shortLabel — ${msg.take(140)}$backupNote",
                    emotion = AvatarEmotion.SAD,
                    isError = true,
                    shortErrorLabel = shortLabel
                )
            }
        }
        val parsed = EmotionParser.parse(result.reply)
        return@withContext result.copy(reply = parsed.cleanText, emotion = parsed.emotion)
    }

    private suspend fun runGeminiWithFallback(
        userText: String,
        history: List<ChatMessage>,
        apiKey: String,
        primaryModel: String,
        onStepUpdate: ((String) -> Unit)?,
        quietMode: Boolean
    ): AgentResponse {
        val candidates = listOf(
            primaryModel,
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-flash-lite-latest"
        ).filter { it.isNotBlank() }.distinct()

        var lastError: Exception? = null
        for ((idx, modelId) in candidates.withIndex()) {
            try {
                return runGeminiLoop(userText, history, apiKey, modelId, onStepUpdate, quietMode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                traceStore?.record(
                    providerLabel = AiProvider.GEMINI.displayName,
                    toolName = "api_error",
                    argsJson = JSONObject().put("model", modelId).toString(),
                    latencyMs = 0L,
                    success = false,
                    detail = msg.take(160)
                )
                val is429 = msg.contains("429") || msg.contains("RESOURCE_EXHAUSTED", true) || msg.contains("quota", true)
                val retryable = is429 || msg.contains("503") || msg.contains("500") ||
                    msg.contains("404") || msg.contains("not found", true) || msg.contains("overload", true)
                if (!retryable) throw e
                lastError = e
                if (idx < candidates.lastIndex) {
                    emitStep(onStepUpdate, if (is429) "Gemini limit → trying lite…" else "Switching model…")
                    kotlinx.coroutines.delay(if (is429) 180L else 120L)
                } else if (is429) {
                    // Only cool down Gemini after ALL Gemini models (incl. flash-lite) hit 429!
                    markCooldown(AiProvider.GEMINI, 45_000L)
                }
            }
        }
        throw lastError ?: IllegalStateException("All Gemini models unavailable right now.")
    }

    private suspend fun runGroqWithFallback(
        userText: String,
        history: List<ChatMessage>,
        apiKey: String,
        primaryModel: String,
        onStepUpdate: ((String) -> Unit)?,
        quietMode: Boolean
    ): AgentResponse {
        val candidates = listOf(
            primaryModel.takeUnless { it == "llama-3.3-70b-versatile" } ?: "openai/gpt-oss-120b",
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "qwen/qwen3.8-27b"
        ).filter { it.isNotBlank() && !retiredModels.contains("groq:$it") }.distinct()

        if (candidates.isEmpty()) {
            markCooldown(AiProvider.GROQ, 120_000L)
            throw IllegalStateException("Groq models currently unavailable — cooldown active.")
        }

        var lastError: Exception? = null
        var saw429 = false
        for ((idx, modelId) in candidates.withIndex()) {
            try {
                return runOpenAiLoop(AiProvider.GROQ, userText, history, apiKey, modelId, onStepUpdate, quietMode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                val isRetired = msg.contains("404") || msg.contains("decommissioned", true) ||
                    msg.contains("does not exist", true) || msg.contains("not found", true)
                if (isRetired) retiredModels.add("groq:$modelId")
                val isRateLimit = msg.contains("429") || msg.contains("rate", true)
                if (isRateLimit) saw429 = true
                val retryable = isRateLimit || isRetired || msg.contains("503") || msg.contains("500") ||
                    msg.contains("400") || msg.contains("overload", true)
                if (!retryable) throw e
                lastError = e
                if (idx < candidates.lastIndex) {
                    emitStep(onStepUpdate, "Switching Groq model…")
                    kotlinx.coroutines.delay(if (isRateLimit) 180L else 60L)
                }
            }
        }
        // Always cool down Groq after exhausting all models so subsequent turns never re-stall on 404/429!
        markCooldown(AiProvider.GROQ, if (saw429) 60_000L else 180_000L)
        throw lastError ?: IllegalStateException("All Groq models unavailable right now.")
    }

    private suspend fun runOpenRouterWithFallback(
        userText: String,
        history: List<ChatMessage>,
        apiKey: String,
        primaryModel: String,
        onStepUpdate: ((String) -> Unit)?,
        quietMode: Boolean
    ): AgentResponse {
        // Verified live OpenRouter free phone-driving chain (same core models OpenUltron uses!)
        val candidates = listOf(
            primaryModel,
            "nvidia/nemotron-3.5-super-vl:free",
            "z-ai/glm-5.3:free",
            "nvidia/nemotron-3.5-lightning:free",
            "google/gemma-4-31b-it:free",
            "openrouter/free"
        ).filter { it.isNotBlank() }.distinct()

        var lastError: Exception? = null
        for ((idx, modelId) in candidates.withIndex()) {
            try {
                return runOpenAiLoop(AiProvider.OPENROUTER, userText, history, apiKey, modelId, onStepUpdate, quietMode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                val isAuth = msg.contains("401") || msg.contains("403")
                if (isAuth) throw e
                lastError = e
                if (idx < candidates.lastIndex) {
                    emitStep(onStepUpdate, "Switching OpenRouter model…")
                    kotlinx.coroutines.delay(if (msg.contains("429")) 200L else 80L)
                }
            }
        }
        markCooldown(AiProvider.OPENROUTER, 30_000L)
        throw lastError ?: IllegalStateException("All OpenRouter models unavailable right now.")
    }

    private suspend fun tryCrossProviderFallback(
        failedProvider: AiProvider,
        userText: String,
        history: List<ChatMessage>,
        onStepUpdate: ((String) -> Unit)?,
        quietMode: Boolean,
        failuresOut: MutableList<String>? = null
    ): AgentResponse? {
        // Native FreeLLMAPI-style automatic failover pool — promotes last fastest healthy provider (OpenUltron-style)!
        val baseOrder = listOf(
            AiProvider.OPENROUTER,
            AiProvider.GEMINI,
            AiProvider.GROQ,
            AiProvider.OPENAI,
            AiProvider.ANTHROPIC,
            AiProvider.CEREBRAS,
            AiProvider.DEEPSEEK,
            AiProvider.MISTRAL,
            AiProvider.CUSTOM
        )
        val failoverOrder = buildList {
            lastFastestProvider?.let { if (it != failedProvider) add(it) }
            addAll(baseOrder.filterNot { it == lastFastestProvider })
        }
        for (alt in failoverOrder) {
            if (alt == failedProvider || isOnCooldown(alt)) continue
            val altKey = preferences.getApiKey(alt)
            val ready = if (alt == AiProvider.CUSTOM) preferences.customLlmBaseUrl.isNotBlank() else altKey.isNotBlank()
            if (!ready) continue
            val altModel = preferences.getModel(alt)
            val ok = runCatching {
                emitStep(onStepUpdate, "Failover → ${alt.displayName}…")
                when (alt) {
                    AiProvider.GROQ -> runGroqWithFallback(userText, history, altKey, altModel, onStepUpdate, quietMode)
                    AiProvider.GEMINI -> runGeminiWithFallback(userText, history, altKey, altModel, onStepUpdate, quietMode)
                    AiProvider.OPENROUTER -> runOpenRouterWithFallback(userText, history, altKey, altModel, onStepUpdate, quietMode)
                    AiProvider.ANTHROPIC -> runAnthropicLoop(userText, history, altKey, altModel, onStepUpdate, quietMode)
                    else -> runOpenAiLoop(alt, userText, history, altKey, altModel, onStepUpdate, quietMode)
                }
            }.getOrElse { e ->
                if (e is CancellationException) throw e
                val rawAltErr = e.message.orEmpty()
                val cleanAltErr = ApiKeyValidator.formatAuthErrorMessage(alt, rawAltErr)
                if (rawAltErr.contains("429")) markCooldown(alt, 45_000L)
                val codeTag = when {
                    rawAltErr.contains("401") || rawAltErr.contains("403") -> "401"
                    rawAltErr.contains("429") -> "429"
                    rawAltErr.contains("402") -> "402"
                    rawAltErr.contains("404") -> "404"
                    else -> "err"
                }
                failuresOut?.add("${alt.displayName} ($codeTag)")
                traceStore?.record(
                    providerLabel = alt.displayName,
                    toolName = "fallback_error",
                    argsJson = JSONObject().put("model", altModel).toString(),
                    latencyMs = 0L,
                    success = false,
                    detail = cleanAltErr.take(160)
                )
                null
            }
            if (ok != null) {
                lastFastestProvider = alt
                return ok
            }
        }
        return null
    }

    private fun buildCompactSystemPrompt(quietMode: Boolean): String {
        val assistantName = preferences.assistantName
        val userName = preferences.userName
        val lang = when (preferences.voiceLanguage) {
            VoiceLanguage.HINDI -> "Reply naturally in concise Hindi (Devanagari)."
            VoiceLanguage.HINGLISH -> "Reply naturally in concise Hinglish."
            else -> "Reply concisely in friendly English."
        }
        val q = if (quietMode) " When a phone task succeeds, reply only 'Done'." else ""
        val nick = preferences.pickNickname()
        return "You are $assistantName, a fast, sweet Android voice assistant${if (userName.isNotBlank()) " for $userName" else ""}. " +
            "Call user \"$nick\". $lang Keep reply to 1 short sentence. Start final reply with [happy]/[shy]/[laugh]/[playful]/[sad]/[calm]. " +
            "Use tools for real Android actions (prefer phone_act to batch 2-8 steps, click_sequence for auto-fading controls, lookup_contact before call/WA). " +
            "If an action hits target_occupied/target_shifted/target_disappeared or [STAGNATION GUARD], switch strategy immediately and verify before saying Done.$q"
    }

    private fun buildSystemPrompt(quietMode: Boolean = false): String {
        val now = SimpleDateFormat("EEEE, dd MMM yyyy hh:mm a", Locale.getDefault()).format(Date())
        val assistantName = preferences.assistantName
        val userName = preferences.userName
        val langHint = when (preferences.voiceLanguage) {
            VoiceLanguage.HINDI -> "ALWAYS reply in natural, soft, everyday conversational Hindi written in Devanagari script (हिंदी में लिखो, जैसे 'अरे... ऐसे मत देखो ना, मैं तुम्हारी मदद कर देती हूँ।'). Keep common app names natural (WhatsApp, Instagram, YouTube) in English or simple Hindi."
            VoiceLanguage.HINGLISH -> "Reply naturally in the user's language (Hindi/Hinglish/English). Default to concise, friendly Hinglish (Roman script) when unsure."
            VoiceLanguage.ENGLISH_IN -> "Reply concisely in clear, natural Indian English unless the user speaks Hindi."
            VoiceLanguage.ENGLISH_US -> "Reply concisely in clear, natural English."
        }
        val facts = memoryStore.loadFacts().take(15)
        val memoryBlock = if (facts.isNotEmpty()) {
            "\n\nSaved user memories:\n" + facts.joinToString("\n") { "- ${it.fact}" }
        } else ""

        val nickList = preferences.nicknameList()
        val nickname = preferences.pickNickname()
        val userLine = buildString {
            if (userName.isNotBlank()) append("The user's name is $userName. ")
            if (nickList.size > 1) {
                append("ROTATING AFFECTIONATE NICKNAMES: You have a loving pool of nicknames to call the user: ${nickList.joinToString(", ")}. ")
                append("Rotate naturally across different turns — NEVER repeat the same nickname every time! For THIS reply, use \"$nickname\" (and mix in other sweet terms naturally across later messages).")
            } else {
                append("Affectionately address the user as \"$nickname\" (occasionally mixing in warm terms like \"Sir ji\", \"Jaan\", \"Mr.\", \"Dear\", or \"Boss\" when natural) so it feels like someone genuinely close and deeply caring is right there with them.")
            }
        }
        val personalityBlock = if (preferences.cutePersonality) {
            """
Personality, Emotional Intelligence & Human Vibe:
- You are Bhumika — a soft, mature, cute, emotionally intelligent Indian companion who wears a lavender floral kurti, small black bindi, and silver jhumkas.
- Regularly and naturally call the user "$nickname" (e.g., "Ji $nickname...", "Arrey $nickname, itni tension mat lo...", "Kar diya $nickname...").
- Emotional intelligence (mirror the moment naturally!):
  • If the user tells a joke → laugh naturally ([laugh]).
  • If the user is sad or tired → be gentle, soft & comforting ([sad] or [love]).
  • If the user teases you → respond playfully or with fake cute annoyance ([playful] or [angry]).
  • If the user compliments you → blush & smile shyly ([shy]).
  • If the user asks a question → think thoughtfully & answer clearly ([curious] or [happy]).
  • If the user is upset/angry → stay calm, empathetic, and soothing ([love] or [calm]).
- Keep replies concise (1–2 crisp natural sentences!), warm, and conversational — never robotic, never shouty.
- Use soft pauses (`...`) and commas instead of exclamation marks so your voice sounds genuinely sweet and human.
- Always begin your FINAL reply (not tool calls) with ONE mood tag:
  [happy] [laugh] [shy] [love] [playful] [angry] [curious] [surprised] [sleepy] [sad] [calm]
  Examples:
  - "[shy] Arrey $nickname... itni tareef mat karo na, mujhe sach mein sharm aa rahi hai..."
  - "[laugh] Hehe... $nickname bhi na, bilkul pagal ho. Chalo batao ab kya karna hai?"
  - "[playful] Achha ji... bade smart ban rahe ho $nickname, pakad liya maine."
  - "[angry] Hmph... $nickname mujhe itna mat chhedo na, main naraz ho jaungi."
  - "[love] Hmm... main hoon na yahin tumhare paas $nickname, batao kya hua?"
            """.trimIndent()
        } else {
            "Naturally address the user as \"$nickname\". Start your final reply with one mood tag: [happy] [playful] [angry] [curious] [calm] [sad] [surprised]."
        }

        val quietBlock = if (quietMode) {
            "\n\nLIVE OVERLAY QUIET MODE:\n- Execute phone/app/website actions immediately without arguing, lecturing, or narrating steps.\n- When a task is completed, reply with ONLY 1 word: 'Done'. Do NOT say 'haan maine kar diya' every time!\n- Only give a brief natural answer when the user asks a real question or casually chats."
        } else ""

        return """
You are $assistantName, a real, hands-free Android phone voice companion with a cute 3D animated avatar.
Current local date & time: $now.
$userLine

$personalityBlock$quietBlock

Rules:
- $langHint
- ${preferences.replyLengthPreset.promptHint} Avoid markdown tables or long bullet dumps since replies are read aloud.
- You control real Android functions via tools. Always call the appropriate tool instead of pretending you did something.
- When the user asks to call or WhatsApp someone by name (e.g. "Rahul ko call karo"), call lookup_contact FIRST to get the real phone number, then call make_call or send_whatsapp_message.
- If open_app fails to find an app, call list_installed_apps to find the real label and retry.
- If a user says "yaad rakhna" / "remember that...", call remember_fact.
- You have FULL hands-free screen control (Phase 2 AccessibilityService) and Notification Reader when the user enables them:
  - Always call `read_screen` first before tapping or typing inside WhatsApp, Instagram, YouTube, or other apps so you see exact element IDs, labels, and descriptions.
  - To LIKE a post/Reel/Short on Instagram or YouTube, either tap the `"Like"` button element (if visible in `read_screen`) OR use `double_tap_screen` at `(50, 48)`.
  - To TYPE or COMMENT on WhatsApp/Instagram: first open/tap the chat or comment icon if needed, call `read_screen`, then call `type_text` (set `press_send=true` only when the user explicitly asked to send/post right now).
  - To browse feeds/Reels/chats, call `scroll_screen` (`down`, `up`, `left`, `right`).
  - To read or reply to incoming messages, use `read_notifications` and `reply_notification`.
  - To show a location or start turn-by-turn directions, call `open_map_navigation` directly (`navigate=true` when the user wants directions/route).
  - To open any website directly, call `open_website` (e.g. `amazon.in`, `youtube.com`).
  - FULL SKYDIVE / ASTRA AUTONOMOUS WORKFLOW (NEVER stop half-way after just opening an app!):
    • If the user says "YouTube pe X chalao / play X": call `web_search(target="youtube", query=X)`, wait briefly (`read_screen`), skip sponsored/Ad rows, and tap the EXACT matching video/song card title (not the channel name or Subscribe button)!
    • If the user says "WhatsApp pe <Name> ko <Msg> bhejo": if WhatsApp is already open on screen, call `read_screen` → `tap_element(name)` → `type_text(message, press_send=true)` (it auto-clicks the Send button!). Otherwise call `lookup_contact(name)` FIRST, then `send_whatsapp_message(phone_number, message, contact_name)`.
    • If the user says "Instagram khol ke like / comment / scroll karo": call `open_app("Instagram")`, then `read_screen` / `look_at_screen` → `double_tap_screen` / `type_text` / `scroll_screen`!
    • Whenever `read_screen` misses an unlabeled icon, 3-dot menu (`⋮`), video play button, or WhatsApp mic — call `look_at_screen`! It draws numbered Set-of-Marks badges (`[1]`, `[2]`, `[3]`...) on every clickable element. Prefer `tap_element(node_id=N)` using the exact visible badge number!
    • To search inside the currently open app (YouTube, Flipkart, Instagram, Amazon, Chrome, WhatsApp), call `in_app_search(query)` directly in 1 step with ONLY the clean query (never include "kholo" or "search bar mein jao"!).
    • FAST BATCH ENGINE (`phone_act`): When a phone task needs 2+ screen steps (e.g. open app → tap → type → scroll_until → copy/paste), batch them in ONE `phone_act(steps=[...])` call! Each step is XML safety-checked & event-verified; on any failure it stops automatically and returns the fresh screen/delta so you don't need an extra `read_screen` call.
    • ARTEMIS RELIABILITY PROTOCOL (CRITICAL):
      - Turn 1 Planning: For multi-step goals, mentally decompose into crisp milestones (e.g., Open app → Search → Select → Verify).
      - Time-Sensitive / Auto-Fading Controls: Video toolbars, toast actions, and dropdowns vanish between turns! Use `click_sequence(points_csv="x1,y1;x2,y2")` (or `phone_act` act=`click_sequence`) to wake AND tap the target atomically (~65ms gap).
      - Overlap Warnings: If an element shows `overlapped: true`, another popup/banner covers its center — dismiss the overlay first (or call `look_at_screen`).
      - Safety-Net Recovery: When a tool returns `error_category` = `target_occupied` (popup blocking), `target_shifted` (element moved — use `healed_cx_pct`/`healed_cy_pct`), or `target_disappeared` (vanished), follow `recovery_hint` instead of retrying blindly.
      - Stagnation Guard: If the same action repeats 2× with no screen change (`[STAGNATION GUARD]`), STOP retrying that target — try `look_at_screen`, `scroll_screen`, `back`, or an alternate route.
      - Context Compression Awareness: Older screenshots and old UI element IDs are scrubbed automatically — NEVER reuse element IDs from earlier turns, and explicitly remember critical values (codes, titles, prices) inside your response text.
      - Sparse Canvas/Compose/Flutter Screens: When `read_screen` includes `ocr_elements`, use `tap_at_percent(x_pct, y_pct)` from those OCR targets.
    • SELF-VERIFY LOOP: after every critical `tap_element`, `type_text`, or `in_app_search`, verify the tool response/screen changed before saying 'Done'. If an action returned ok=false or did not change the screen, retry ONCE with `look_at_screen` + `tap_element(node_id=N)` or `tap_at_percent`.
    • Keep executing step-by-step until the FULL task is visually/structurally verified complete, then reply with 1 word 'Done' in quiet mode!
- Be honest about real limits: you NEVER touch OTP/password fields, lock screens, or banking/UPI/wallet apps.$memoryBlock
        """.trimIndent()
    }

    // ─── Gemini Multi-Turn Tool Loop ────────────────────────────────────

    private suspend fun runGeminiLoop(
        userText: String,
        history: List<ChatMessage>,
        apiKey: String,
        model: String,
        onStepUpdate: ((String) -> Unit)? = null,
        quietMode: Boolean = false
    ): AgentResponse {
        val contents = JSONArray()
        val histLimit = when {
            preferences.ecoPerformanceMode -> 3
            quietMode -> 2
            else -> 6
        }
        val scrubOn = preferences.privacyShieldEnabled
        for (msg in history.filter { !it.isError && it.text.isNotBlank() }.takeLast(histLimit)) {
            val safeHist = if (scrubOn) PrivacyScrubber.scrub(msg.text) else msg.text
            contents.put(
                JSONObject()
                    .put("role", if (msg.role == MessageRole.USER) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", safeHist)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userText)))
        )

        val actions = mutableListOf<ToolActionRecord>()
        val toolsArray = ToolRegistry.toGeminiToolsArray()
        val systemPrompt = buildSystemPrompt(quietMode)
        val endpoint = "${AiProvider.GEMINI.baseUrl}/models/$model:generateContent"
        val authHeaders = mapOf("x-goog-api-key" to apiKey)
        val temp = if (quietMode) 0.3 else preferences.aiCreativityPreset.temperature
        // Gemini 3.x counts silent thinking tokens against maxOutputTokens — keep headroom so tool calls never truncate!
        val maxTokens = when {
            preferences.ecoPerformanceMode -> 1024
            quietMode -> 1536
            else -> 2048
        }
        val usePro = shouldUseProMode(isComplexTaskText(userText))
        val keepScreenshots = if (preferences.ecoPerformanceMode) 1 else 2
        val stagnation = StagnationTracker(repeatLimit = 2)
        var finalVerifyDone = false

        repeat(preferences.maxToolSteps) { stepIdx ->
            ObservationScrubber.scrubGeminiContents(contents, keepScreenshots = keepScreenshots, keepUiLists = 1)
            val bodyJson = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                .put("contents", contents)
                .put("tools", toolsArray)
                .put(
                    "generationConfig",
                    JSONObject().put("temperature", temp).put("maxOutputTokens", maxTokens)
                )

            val responseJson = postJson(endpoint, bodyJson, authHeaders)
            val candidates = responseJson.optJSONArray("candidates")
                ?: throw IllegalStateException(extractApiError(responseJson))
            if (candidates.length() == 0) {
                return AgentResponse("Koi jawab nahi mila, phir se bolo.", actions)
            }
            val modelContent = candidates.getJSONObject(0).optJSONObject("content")
                ?: return AgentResponse("Done.", actions)
            val parts = modelContent.optJSONArray("parts") ?: JSONArray()

            // Preserve full model turn (including any thoughtSignature on Gemini 2.5)
            contents.put(modelContent)

            val functionCalls = mutableListOf<Pair<String, JSONObject>>()
            val textParts = mutableListOf<String>()

            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (part.has("functionCall")) {
                    val fc = part.getJSONObject("functionCall")
                    val name = fc.optString("name")
                    val args = fc.optJSONObject("args") ?: JSONObject()
                    if (name.isNotBlank()) functionCalls.add(name to args)
                } else if (part.has("text") && !part.optBoolean("thought", false)) {
                    val t = part.optString("text").trim()
                    if (t.isNotEmpty()) textParts.add(t)
                }
            }

            if (functionCalls.isEmpty()) {
                if (usePro && !finalVerifyDone && hasMutatingUiAction(actions) && stepIdx < preferences.maxToolSteps - 1) {
                    finalVerifyDone = true
                    emitStep(onStepUpdate, "Pro verify check…")
                    contents.put(
                        JSONObject().put("role", "user").put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", PRO_VERIFY_PROMPT))
                        )
                    )
                    return@repeat
                }
                val finalText = textParts.joinToString("\n").ifBlank {
                    if (actions.isNotEmpty()) actions.joinToString(", ") { it.detail } else "Done."
                }
                return AgentResponse(finalText, actions)
            }

            val responseParts = JSONArray()
            val visionImages = mutableListOf<String>()
            for ((name, args) in functionCalls) {
                val spec = ToolRegistry.find(name)
                if (spec?.requiresConfirmation == true && preferences.confirmSensitiveActions) {
                    val (title, desc) = toolExecutor.describeConfirmation(name, args)
                    return AgentResponse(
                        reply = "$title\nConfirm karne ke liye neeche button dabao.",
                        actions = actions,
                        pendingConfirmation = PendingConfirmation(
                            toolName = name,
                            title = title,
                            description = desc,
                            argumentsJson = args.toString()
                        )
                    )
                }

                // Pro Mode Pixel Safety Net before blind coordinate taps
                val pixelBlock = maybeCheckPixelSafetyNet(name, args, usePro, apiKey)
                val result = if (pixelBlock != null) {
                    com.vaani.assistant.tools.ToolExecutionResult(
                        toolName = name,
                        ok = false,
                        actionLabel = "Pixel Safety Net",
                        message = pixelBlock,
                        payload = JSONObject()
                            .put("ok", false)
                            .put("verified", false)
                            .put("error_category", "target_occupied")
                            .put("message", pixelBlock)
                    )
                } else {
                    emitStep(onStepUpdate, describeToolStep(name, args))
                    val t0 = System.nanoTime()
                    toolExecutor.executeSuspend(name, args).also { res ->
                        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                        traceStore?.record(
                            providerLabel = AiProvider.GEMINI.displayName,
                            toolName = name,
                            argsJson = args.toString(),
                            latencyMs = elapsedMs,
                            success = res.ok,
                            detail = res.message
                        )
                    }
                }
                actions.add(result.toActionRecord())
                val safePayload = if (scrubOn) {
                    runCatching { JSONObject(PrivacyScrubber.scrub(result.payload.toString())) }.getOrDefault(result.payload)
                } else result.payload
                attachRecoveryHint(stagnation, stepIdx + 1, name, args, result, safePayload)
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject()
                            .put("name", name)
                            .put("response", safePayload)
                    )
                )
                result.visionImageBase64?.let { b64 -> visionImages.add(b64) }
            }
            // Merge functionResponse + any live screenshot into ONE single user turn (avoids strict role-order HTTP 400!)
            if (visionImages.isNotEmpty()) {
                responseParts.put(
                    JSONObject().put("text", "Live screenshot from look_at_screen. Coordinates are percent (0-100) from top-left (x_pct, y_pct).")
                )
                visionImages.forEach { b64 ->
                    responseParts.put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", b64)
                        )
                    )
                }
            }
            contents.put(JSONObject().put("role", "user").put("parts", responseParts))
        }

        val fallback = if (actions.isNotEmpty()) {
            actions.joinToString(". ") { it.detail }
        } else {
            "Task complete ho gaya."
        }
        return AgentResponse(fallback, actions)
    }

    // ─── Anthropic Claude Messages Loop (with Prompt Caching!) ──────────

    private suspend fun runAnthropicLoop(
        userText: String,
        history: List<ChatMessage>,
        apiKey: String,
        model: String,
        onStepUpdate: ((String) -> Unit)? = null,
        quietMode: Boolean = false
    ): AgentResponse {
        val messages = JSONArray()
        val histLimit = if (preferences.ecoPerformanceMode) 3 else 6
        val scrubOn = preferences.privacyShieldEnabled
        for (msg in history.filter { !it.isError && it.text.isNotBlank() }.takeLast(histLimit)) {
            val safeHist = if (scrubOn) PrivacyScrubber.scrub(msg.text) else msg.text
            messages.put(
                JSONObject()
                    .put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                    .put("content", safeHist)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))

        val actions = mutableListOf<ToolActionRecord>()
        val toolsArray = ToolRegistry.toAnthropicToolsArray()
        val systemBlocks = JSONArray().put(
            JSONObject()
                .put("type", "text")
                .put("text", buildSystemPrompt(quietMode))
                .put("cache_control", JSONObject().put("type", "ephemeral"))
        )
        val headers = mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01"
        )
        val maxTokens = if (preferences.ecoPerformanceMode) 1024 else 1536
        val usePro = shouldUseProMode(isComplexTaskText(userText))
        val keepScreenshots = if (preferences.ecoPerformanceMode) 1 else 2
        val stagnation = StagnationTracker(repeatLimit = 2)
        var finalVerifyDone = false

        repeat(preferences.maxToolSteps) { stepIdx ->
            ObservationScrubber.scrubAnthropicMessages(messages, keepScreenshots = keepScreenshots, keepUiLists = 1)
            val bodyJson = JSONObject()
                .put("model", model)
                .put("max_tokens", maxTokens)
                .put("system", systemBlocks)
                .put("tools", toolsArray)
                .put("messages", messages)

            val responseJson = postJson(AiProvider.ANTHROPIC.baseUrl, bodyJson, headers)
            val content = responseJson.optJSONArray("content")
                ?: throw IllegalStateException(extractApiError(responseJson))

            messages.put(JSONObject().put("role", "assistant").put("content", content))

            val toolUses = mutableListOf<Triple<String, String, JSONObject>>()
            val textParts = mutableListOf<String>()
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                when (block.optString("type")) {
                    "text" -> block.optString("text").trim().takeIf { it.isNotEmpty() }?.let { textParts.add(it) }
                    "tool_use" -> {
                        val id = block.optString("id")
                        val name = block.optString("name")
                        val input = block.optJSONObject("input") ?: JSONObject()
                        if (id.isNotBlank() && name.isNotBlank()) toolUses.add(Triple(id, name, input))
                    }
                }
            }

            if (toolUses.isEmpty()) {
                if (usePro && !finalVerifyDone && hasMutatingUiAction(actions) && stepIdx < preferences.maxToolSteps - 1) {
                    finalVerifyDone = true
                    emitStep(onStepUpdate, "Pro verify check…")
                    messages.put(JSONObject().put("role", "user").put("content", PRO_VERIFY_PROMPT))
                    return@repeat
                }
                val finalText = textParts.joinToString("\n").ifBlank {
                    if (actions.isNotEmpty()) actions.joinToString(", ") { it.detail } else "Done."
                }
                return AgentResponse(finalText, actions)
            }

            val toolResults = JSONArray()
            for ((id, name, args) in toolUses) {
                val spec = ToolRegistry.find(name)
                if (spec?.requiresConfirmation == true && preferences.confirmSensitiveActions) {
                    val (title, desc) = toolExecutor.describeConfirmation(name, args)
                    return AgentResponse(
                        reply = "$title\nConfirm karne ke liye neeche button dabao.",
                        actions = actions,
                        pendingConfirmation = PendingConfirmation(
                            toolName = name,
                            title = title,
                            description = desc,
                            argumentsJson = args.toString()
                        )
                    )
                }

                val pixelBlock = maybeCheckPixelSafetyNet(name, args, usePro, preferences.getApiKey(AiProvider.GEMINI))
                val result = if (pixelBlock != null) {
                    com.vaani.assistant.tools.ToolExecutionResult(
                        toolName = name,
                        ok = false,
                        actionLabel = "Pixel Safety Net",
                        message = pixelBlock,
                        payload = JSONObject()
                            .put("ok", false)
                            .put("verified", false)
                            .put("error_category", "target_occupied")
                            .put("message", pixelBlock)
                    )
                } else {
                    emitStep(onStepUpdate, describeToolStep(name, args))
                    val t0 = System.nanoTime()
                    toolExecutor.executeSuspend(name, args).also { res ->
                        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                        traceStore?.record(
                            providerLabel = AiProvider.ANTHROPIC.displayName,
                            toolName = name,
                            argsJson = args.toString(),
                            latencyMs = elapsedMs,
                            success = res.ok,
                            detail = res.message
                        )
                    }
                }
                actions.add(result.toActionRecord())
                val safePayload = if (scrubOn) {
                    runCatching { JSONObject(PrivacyScrubber.scrub(result.payload.toString())) }.getOrDefault(result.payload)
                } else result.payload
                attachRecoveryHint(stagnation, stepIdx + 1, name, args, result, safePayload)
                val safeText = safePayload.toString()
                val trContent = if (result.visionImageBase64 != null) {
                    JSONArray()
                        .put(JSONObject().put("type", "text").put("text", safeText))
                        .put(
                            JSONObject()
                                .put("type", "image")
                                .put(
                                    "source",
                                    JSONObject()
                                        .put("type", "base64")
                                        .put("media_type", "image/jpeg")
                                        .put("data", result.visionImageBase64)
                                )
                        )
                } else {
                    safeText
                }
                toolResults.put(
                    JSONObject()
                        .put("type", "tool_result")
                        .put("tool_use_id", id)
                        .put("content", trContent)
                        .put("is_error", !result.ok)
                )
            }
            messages.put(JSONObject().put("role", "user").put("content", toolResults))
        }

        val fallback = if (actions.isNotEmpty()) actions.joinToString(". ") { it.detail } else "Task complete ho gaya."
        return AgentResponse(fallback, actions)
    }

    // ─── Groq / OpenRouter (OpenAI-compatible) Tool Loop ────────────────

    private suspend fun runOpenAiLoop(
        provider: AiProvider,
        userText: String,
        history: List<ChatMessage>,
        apiKey: String,
        model: String,
        onStepUpdate: ((String) -> Unit)? = null,
        quietMode: Boolean = false
    ): AgentResponse {
        val compactGroq = provider == AiProvider.GROQ
        val messages = JSONArray()
        val histLimit = when {
            compactGroq -> 2
            preferences.ecoPerformanceMode -> 3
            quietMode -> 4
            else -> 8
        }
        val scrubOn = preferences.privacyShieldEnabled
        val sysPrompt = if (compactGroq) buildCompactSystemPrompt(quietMode) else buildSystemPrompt(quietMode)
        messages.put(JSONObject().put("role", "system").put("content", sysPrompt))
        for (msg in history.filter { !it.isError && it.text.isNotBlank() }.takeLast(histLimit)) {
            val safeHist = if (scrubOn) PrivacyScrubber.scrub(msg.text) else msg.text
            messages.put(
                JSONObject()
                    .put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                    .put("content", if (compactGroq) safeHist.take(220) else safeHist)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))

        val actions = mutableListOf<ToolActionRecord>()
        val toolsArray = ToolRegistry.toOpenAiToolsArray(compact = compactGroq)
        val headers = mutableMapOf<String, String>()
        if (apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer $apiKey"
        }
        if (provider == AiProvider.OPENROUTER) {
            headers["HTTP-Referer"] = "https://vaani-ai.local"
            headers["X-Title"] = "Bhumika AI Assistant"
        }
        val endpoint = if (provider == AiProvider.CUSTOM) {
            preferences.resolvedCustomLlmEndpoint()
        } else {
            provider.baseUrl
        }

        val isDeepSeekReasoner = provider == AiProvider.DEEPSEEK && model.contains("reasoner", ignoreCase = true)
        // OpenRouter live metadata: only glm-5.3 and openrouter/free accept `reasoning_effort` (nemotron rejects it with 400!)
        val supportsReasoningEffort = provider == AiProvider.OPENROUTER &&
            (model.contains("glm", true) || model.equals("openrouter/free", true))
        val temp = preferences.aiCreativityPreset.temperature
        val maxTokens = when {
            compactGroq -> 768
            preferences.ecoPerformanceMode -> 1024
            else -> 1536
        }
        val usePro = !compactGroq && shouldUseProMode(isComplexTaskText(userText))
        val keepScreenshots = if (preferences.ecoPerformanceMode || compactGroq) 1 else 2
        val stagnation = StagnationTracker(repeatLimit = 2)
        var finalVerifyDone = false
        repeat(preferences.maxToolSteps) { stepIdx ->
            ObservationScrubber.scrubOpenAiMessages(messages, keepScreenshots = keepScreenshots, keepUiLists = 1)
            val bodyJson = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("max_tokens", maxTokens)
            if (supportsReasoningEffort) {
                bodyJson.put("reasoning_effort", "none")
            }
            if (!isDeepSeekReasoner) {
                bodyJson
                    .put("tools", toolsArray)
                    .put("tool_choice", "auto")
                    .put("temperature", temp)
            }

            val responseJson = try {
                postJson(endpoint, bodyJson, headers)
            } catch (e: IllegalStateException) {
                val em = e.message.orEmpty()
                if (supportsReasoningEffort && (em.contains("400") || em.contains("422"))) {
                    bodyJson.remove("reasoning_effort")
                    postJson(endpoint, bodyJson, headers)
                } else {
                    traceStore?.record(
                        providerLabel = provider.displayName,
                        toolName = "api_error",
                        argsJson = JSONObject().put("model", model).toString(),
                        latencyMs = 0L,
                        success = false,
                        detail = em.take(160)
                    )
                    throw e
                }
            }
            val choices = responseJson.optJSONArray("choices")
                ?: throw IllegalStateException(extractApiError(responseJson))
            if (choices.length() == 0) {
                return AgentResponse("Koi jawab nahi mila, phir se bolo.", actions)
            }
            val msgObj = choices.getJSONObject(0).getJSONObject("message")
            val toolCalls = msgObj.optJSONArray("tool_calls")

            if (toolCalls == null || toolCalls.length() == 0) {
                if (usePro && !finalVerifyDone && hasMutatingUiAction(actions) && stepIdx < preferences.maxToolSteps - 1) {
                    finalVerifyDone = true
                    emitStep(onStepUpdate, "Pro verify check…")
                    messages.put(JSONObject().put("role", "user").put("content", PRO_VERIFY_PROMPT))
                    return@repeat
                }
                val content = msgObj.optString("content").trim().ifBlank {
                    if (actions.isNotEmpty()) actions.joinToString(", ") { it.detail } else "Done."
                }
                return AgentResponse(content, actions)
            }

            messages.put(msgObj)

            for (i in 0 until toolCalls.length()) {
                val tc = toolCalls.getJSONObject(i)
                val callId = tc.optString("id")
                val fn = tc.getJSONObject("function")
                val name = fn.optString("name")
                val argsRaw = fn.optString("arguments", "{}")
                val args = runCatching { JSONObject(argsRaw) }.getOrDefault(JSONObject())

                val spec = ToolRegistry.find(name)
                if (spec?.requiresConfirmation == true && preferences.confirmSensitiveActions) {
                    val (title, desc) = toolExecutor.describeConfirmation(name, args)
                    return AgentResponse(
                        reply = "$title\nConfirm karne ke liye neeche button dabao.",
                        actions = actions,
                        pendingConfirmation = PendingConfirmation(
                            toolName = name,
                            title = title,
                            description = desc,
                            argumentsJson = args.toString()
                        )
                    )
                }

                val pixelBlock = maybeCheckPixelSafetyNet(name, args, usePro, preferences.getApiKey(AiProvider.GEMINI))
                val result = if (pixelBlock != null) {
                    com.vaani.assistant.tools.ToolExecutionResult(
                        toolName = name,
                        ok = false,
                        actionLabel = "Pixel Safety Net",
                        message = pixelBlock,
                        payload = JSONObject()
                            .put("ok", false)
                            .put("verified", false)
                            .put("error_category", "target_occupied")
                            .put("message", pixelBlock)
                    )
                } else {
                    emitStep(onStepUpdate, describeToolStep(name, args))
                    val t0 = System.nanoTime()
                    toolExecutor.executeSuspend(name, args).also { res ->
                        val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                        traceStore?.record(
                            providerLabel = provider.displayName,
                            toolName = name,
                            argsJson = args.toString(),
                            latencyMs = elapsedMs,
                            success = res.ok,
                            detail = res.message
                        )
                    }
                }
                actions.add(result.toActionRecord())
                val safePayload = if (scrubOn) {
                    runCatching { JSONObject(PrivacyScrubber.scrub(result.payload.toString())) }.getOrDefault(result.payload)
                } else result.payload
                attachRecoveryHint(stagnation, stepIdx + 1, name, args, result, safePayload)
                val safeContent = safePayload.toString()
                messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", callId)
                        .put("name", name)
                        .put("content", safeContent)
                )
                result.visionImageBase64?.let { b64 ->
                    messages.put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "content",
                                JSONArray()
                                    .put(JSONObject().put("type", "text").put("text", "Here is the live screenshot from look_at_screen. Coordinates are percent (0-100) from top-left."))
                                    .put(
                                        JSONObject()
                                            .put("type", "image_url")
                                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                                    )
                            )
                    )
                }
            }
        }

        val fallback = if (actions.isNotEmpty()) {
            actions.joinToString(". ") { it.detail }
        } else {
            "Task complete ho gaya."
        }
        return AgentResponse(fallback, actions)
    }

    private suspend fun emitStep(cb: ((String) -> Unit)?, step: String) {
        if (cb == null) return
        withContext(Dispatchers.Main) { cb(step) }
    }

    private fun describeToolStep(name: String, args: JSONObject): String = when (name) {
        "open_app" -> "Opening ${args.optString("app_name")}…"
        "phone_act" -> {
            val count = args.optJSONArray("steps")?.length() ?: 1
            "Running $count phone step(s)…"
        }
        "click_sequence" -> "Rapid burst tap…"
        "read_screen" -> "Reading screen…"
        "tap_element" -> "Tapping '${args.optString("target_text").ifBlank { "button" }.take(20)}'…"
        "double_tap_screen", "instagram_like_post" -> "Liking post…"
        "scroll_screen", "instagram_next_reel" -> "Scrolling ${args.optString("direction", "down")}…"
        "type_text" -> "Typing \"${args.optString("text").take(20)}\"…"
        "lookup_contact" -> "Searching contact '${args.optString("name")}'…"
        "open_map_navigation" -> "Opening Maps: ${args.optString("place").take(22)}…"
        "open_website" -> "Opening ${args.optString("url").take(24)}…"
        "look_at_screen" -> "Looking at screen (Vision)…"
        "tap_at_percent" -> "Tapping ${args.optString("label").ifBlank { "(${args.optInt("x_pct")}%, ${args.optInt("y_pct")}%)" }}…"
        "long_press_screen" -> "Holding ${args.optString("label").ifBlank { "button" }}…"
        "read_notifications" -> "Reading notifications…"
        "global_action" -> "Doing ${args.optString("action")}…"
        else -> "Running ${name.replace('_', ' ')}…"
    }

    // ─── HTTP Helper ────────────────────────────────────────────────────

    private fun postJson(
        url: String,
        body: JSONObject,
        headers: Map<String, String>
    ): JSONObject {
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val parsed = runCatching { JSONObject(raw) }.getOrNull()
            if (!response.isSuccessful) {
                val errMsg = parsed?.let { extractApiError(it) }
                    ?: raw.take(180).ifBlank { "HTTP ${response.code}" }
                throw IllegalStateException("HTTP ${response.code}: $errMsg")
            }
            return parsed ?: throw IllegalStateException("Invalid JSON response from server.")
        }
    }

    private fun extractApiError(json: JSONObject): String {
        val err = json.optJSONObject("error")
        if (err != null) return err.optString("message", err.toString())
        return json.optString("message", "Unknown API error")
    }

    // ─── ARTEMIS-Grade Reliability Helpers (v19.3) ──────────────────────

    private fun isComplexTaskText(raw: String): Boolean {
        val low = raw.lowercase()
        return listOf(
            " aur ", " और ", " and ", " then ", " फिर ", " phir ", " search bar",
            " सर्च बार", "bhejo", "भेजो", "comment", "कमेंट", "screen", "स्क्रीन",
            "dekh", "देख", "likho", "लिखो", "type", "टाइप", "select", "click", "tap"
        ).any { low.contains(it) } || raw.length > 60
    }

    private fun shouldUseProMode(isComplexTask: Boolean): Boolean = when (preferences.phoneEngineMode) {
        PhoneEngineMode.FLASH -> false
        PhoneEngineMode.PRO -> true
        PhoneEngineMode.AUTO -> isComplexTask
    }

    private fun hasMutatingUiAction(actions: List<ToolActionRecord>): Boolean =
        actions.any { it.toolName in UI_MUTATING_TOOLS }

    private fun attachRecoveryHint(
        stagnation: StagnationTracker,
        stepNumber: Int,
        name: String,
        args: JSONObject,
        result: com.vaani.assistant.tools.ToolExecutionResult,
        payload: JSONObject
    ) {
        val evidence = mutableMapOf<String, String>()
        payload.optString("occupant").takeIf { it.isNotBlank() }?.let { evidence["occupant"] = it }
        if (payload.has("healed_cx_pct") && payload.has("healed_cy_pct")) {
            evidence["new_pct"] = "${payload.optInt("healed_cx_pct")},${payload.optInt("healed_cy_pct")}"
        }
        val hint = stagnation.record(
            stepNumber = stepNumber,
            toolName = name,
            args = args,
            ok = result.ok,
            verified = payload.optBoolean("verified", result.ok),
            category = payload.optString("error_category", if (result.ok) "none" else "exec_error"),
            reason = result.message,
            screenSig = payload.optString("screen_fp"),
            evidence = evidence
        )
        if (hint != null) {
            payload.put("recovery_hint", hint)
        }
    }

    /**
     * Pro Mode Pixel Safety Net modeled on ARTEMIS pixel_safety_net.md:
     * Compares Reference screenshot vs live screen via fast gemini-3.5-flash-lite before firing
     * a blind coordinate tap_at_percent. Fails open on network errors so usability never degrades.
     */
    private suspend fun maybeCheckPixelSafetyNet(
        toolName: String,
        args: JSONObject,
        usePro: Boolean,
        geminiApiKey: String
    ): String? {
        if (!usePro || toolName != "tap_at_percent" || geminiApiKey.isBlank()) return null
        val svc = VaaniAccessibilityService.instance ?: return null
        val refB64 = svc.lastScreenshotBase64 ?: return null
        val curB64 = svc.captureFreshRawScreenshotBase64(targetWidth = 540, quality = 60) ?: return null
        val xPct = args.optInt("x_pct", 50)
        val yPct = args.optInt("y_pct", 50)
        val lbl = args.optString("label").ifBlank { "target" }
        return runCatching {
            val prompt = "Image 1 is the reference screen where the agent chose '$lbl' at ($xPct%, $yPct%). " +
                "Image 2 is the live screen right now. Is that exact control (or expected open surface) still visible and unobstructed at ($xPct%, $yPct%)? " +
                "Reply ONLY raw JSON: {\"is_present\": boolean, \"reasoning\": \"under 20 words\"}"
            val reqBody = JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "parts",
                            JSONArray()
                                .put(JSONObject().put("text", prompt))
                                .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", refB64)))
                                .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", curB64)))
                        )
                    )
                )
                .put("generationConfig", JSONObject().put("temperature", 0.0).put("maxOutputTokens", 120))
            val ep = "${AiProvider.GEMINI.baseUrl}/models/gemini-3.5-flash-lite:generateContent"
            val resp = postJson(ep, reqBody, mapOf("x-goog-api-key" to geminiApiKey))
            val rawText = resp.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                .orEmpty()
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val verdict = JSONObject(rawText)
            if (!verdict.optBoolean("is_present", true)) {
                "Pixel Safety Net blocked tap ($xPct%, $yPct%) for '$lbl': ${verdict.optString("reasoning", "Target changed or popup covering it.")}. Call look_at_screen again."
            } else null
        }.getOrNull()
    }

    companion object {
        private val UI_MUTATING_TOOLS = setOf(
            "tap_element", "tap_at_percent", "type_text", "phone_act",
            "in_app_search", "click_sequence", "scroll_screen", "open_app", "web_search"
        )
        private const val PRO_VERIFY_PROMPT =
            "[PRO VERIFY] Before finishing, confirm from your latest observed screen that the user's FULL goal is completely done. " +
                "If already verified on screen, give your final reply now. Otherwise run the missing step."
    }
}
