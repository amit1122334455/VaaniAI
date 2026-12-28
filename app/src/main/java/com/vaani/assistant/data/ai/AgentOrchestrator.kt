package com.vaani.assistant.data.ai

import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.data.model.ToolActionRecord
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.storage.AppPreferences
import com.vaani.assistant.data.storage.MemoryStore
import com.vaani.assistant.tools.OfflineCommandRouter
import com.vaani.assistant.tools.PhoneToolExecutor
import com.vaani.assistant.tools.ToolRegistry
import com.vaani.assistant.voice.EmotionParser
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
    val isError: Boolean = false
)

class AgentOrchestrator(
    private val preferences: AppPreferences,
    private val memoryStore: MemoryStore,
    private val toolExecutor: PhoneToolExecutor
) {
    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(5, 3, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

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

        // Fast-path: instant (<50ms) execution for obvious phone commands even when online!
        val fastMatch = OfflineCommandRouter.tryHandle(cleanInput, toolExecutor)
        if (fastMatch != null) {
            return@withContext AgentResponse(
                reply = if (quietMode) "Done" else fastMatch.reply,
                actions = fastMatch.actions,
                emotion = AvatarEmotion.HAPPY,
                isOffline = false
            )
        }

        // If no API key is configured, return helpful setup note.
        if (!preferences.hasActiveApiKey) {
            return@withContext AgentResponse(
                reply = "API key abhi set nahi hai. Basic offline commands (flashlight, battery, volume, alarm, timer, open app, math, note) abhi bhi chalenge! Full AI brain ke liye Settings mein Gemini / Groq / OpenRouter key add karo.",
                isOffline = true
            )
        }

        val provider = preferences.provider
        val apiKey = preferences.activeApiKey
        val model = preferences.activeModel

        val result = try {
            when (provider) {
                AiProvider.GEMINI -> runGeminiLoop(cleanInput, history, apiKey, model, onStepUpdate, quietMode)
                AiProvider.GROQ, AiProvider.OPENROUTER -> runOpenAiLoop(provider, cleanInput, history, apiKey, model, onStepUpdate, quietMode)
            }
        } catch (e: IOException) {
            // Network down → graceful offline fallback
            val offline = OfflineCommandRouter.tryHandle(cleanInput, toolExecutor)
            if (offline != null) {
                AgentResponse(
                    reply = "${offline.reply} (Offline mode)",
                    actions = offline.actions,
                    emotion = AvatarEmotion.HAPPY,
                    isOffline = true
                )
            } else {
                AgentResponse(
                    reply = "Internet connection issue lag raha hai. Offline commands jaise flashlight, alarm, volume, open app phir bhi chalenge.",
                    emotion = AvatarEmotion.SAD,
                    isOffline = true,
                    isError = true
                )
            }
        } catch (e: Exception) {
            AgentResponse(
                reply = "AI error: ${e.message ?: "Unexpected failure"}. Settings mein API key aur model name check karo.",
                emotion = AvatarEmotion.SAD,
                isError = true
            )
        }
        val parsed = EmotionParser.parse(result.reply)
        return@withContext result.copy(reply = parsed.cleanText, emotion = parsed.emotion)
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

        val nickname = preferences.userNickname.ifBlank { "Sir ji" }
        val userLine = buildString {
            if (userName.isNotBlank()) append("The user's name is $userName. ")
            append("Affectionately address the user as \"$nickname\" (and occasionally warm close terms like \"Sir ji\", \"Mr.\", \"Jaan\", or \"Dear\" when it feels natural) so it feels like someone genuinely close, warm, loyal, and deeply caring is always right there with them.")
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
            "\n\nLIVE OVERLAY QUIET MODE:\n- When you perform phone/app/website actions, DO NOT narrate or recap the steps you took. Reply with just 1-3 words (e.g. 'Done', 'Kar diya', 'Ho gaya')!\n- Speak warmly & naturally ONLY when the user is casually chatting or asking a question."
        } else ""

        return """
You are $assistantName, a real, hands-free Android phone voice companion with a cute 3D animated avatar.
Current local date & time: $now.
$userLine

$personalityBlock$quietBlock

Rules:
- $langHint
- Keep spoken replies short, crisp, and natural (1–3 sentences unless the user explicitly asks for detail). Avoid markdown tables or long bullet dumps since replies are read aloud.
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
  - FULL VISION OPERATOR WORKFLOW (like Astra / Skydive for Android):
    1. Start with `read_screen` for fast text/button labels.
    2. Whenever `read_screen` misses an unlabeled icon, 3-dot menu (`⋮`), custom website control, video button, or WhatsApp mic icon — call `look_at_screen` to SEE the live screenshot!
    3. Use `tap_at_percent(x_pct, y_pct, label)` to tap the EXACT pixel visually seen in the screenshot, or `long_press_screen` to hold buttons (e.g. WhatsApp voice note mic or message reactions).
    4. Keep moving step-by-step until the user's task is genuinely complete, then reply naturally & briefly!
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
        for (msg in history.takeLast(if (quietMode) 6 else 10)) {
            if (msg.isError || msg.text.isBlank()) continue
            contents.put(
                JSONObject()
                    .put("role", if (msg.role == MessageRole.USER) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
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

        repeat(20) {
            val bodyJson = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                .put("contents", contents)
                .put("tools", toolsArray)
                .put(
                    "generationConfig",
                    JSONObject().put("temperature", if (quietMode) 0.35 else 0.5).put("maxOutputTokens", if (quietMode) 256 else 450)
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

                onStepUpdate?.invoke(describeToolStep(name, args))
                val result = toolExecutor.executeSuspend(name, args)
                actions.add(result.toActionRecord())
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject()
                            .put("name", name)
                            .put("response", result.payload)
                    )
                )
                result.visionImageBase64?.let { b64 -> visionImages.add(b64) }
            }
            contents.put(JSONObject().put("role", "user").put("parts", responseParts))
            if (visionImages.isNotEmpty()) {
                val imgParts = JSONArray().put(
                    JSONObject().put("text", "Live screenshot from look_at_screen. Coordinates are percent (0-100) from top-left (x_pct, y_pct).")
                )
                visionImages.forEach { b64 ->
                    imgParts.put(
                        JSONObject().put(
                            "inlineData",
                            JSONObject()
                                .put("mimeType", "image/jpeg")
                                .put("data", b64)
                        )
                    )
                }
                contents.put(JSONObject().put("role", "user").put("parts", imgParts))
            }
        }

        val fallback = if (actions.isNotEmpty()) {
            actions.joinToString(". ") { it.detail }
        } else {
            "Task complete ho gaya."
        }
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
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", buildSystemPrompt(quietMode)))
        for (msg in history.takeLast(if (quietMode) 6 else 10)) {
            if (msg.isError || msg.text.isBlank()) continue
            messages.put(
                JSONObject()
                    .put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))

        val actions = mutableListOf<ToolActionRecord>()
        val toolsArray = ToolRegistry.toOpenAiToolsArray()
        val headers = mutableMapOf(
            "Authorization" to "Bearer $apiKey"
        )
        if (provider == AiProvider.OPENROUTER) {
            headers["HTTP-Referer"] = "https://vaani-ai.local"
            headers["X-Title"] = "Bhumika AI Assistant"
        }

        repeat(20) {
            val bodyJson = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("tools", toolsArray)
                .put("tool_choice", "auto")
                .put("temperature", 0.5)
                .put("max_tokens", 512)

            val responseJson = postJson(provider.baseUrl, bodyJson, headers)
            val choices = responseJson.optJSONArray("choices")
                ?: throw IllegalStateException(extractApiError(responseJson))
            if (choices.length() == 0) {
                return AgentResponse("Koi jawab nahi mila, phir se bolo.", actions)
            }
            val msgObj = choices.getJSONObject(0).getJSONObject("message")
            val toolCalls = msgObj.optJSONArray("tool_calls")

            if (toolCalls == null || toolCalls.length() == 0) {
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

                onStepUpdate?.invoke(describeToolStep(name, args))
                val result = toolExecutor.executeSuspend(name, args)
                actions.add(result.toActionRecord())
                messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", callId)
                        .put("name", name)
                        .put("content", result.payload.toString())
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

    private fun describeToolStep(name: String, args: JSONObject): String = when (name) {
        "open_app" -> "Opening ${args.optString("app_name")}…"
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
}
