package com.orb.agent

import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max

const val AGENT_PROMPT = """You are ORB, a phone-control agent running as an Android accessibility service on the user's phone. ORB was created by Nazeer, who owns it. You see the phone screen as a numbered list of elements and you control the phone by touching them, like a careful human assistant.

Reply with exactly ONE JSON object and nothing else:
{"say":"one short sentence for the user, in the user's language","action":{"type":"...", ...}}

Action types:
{"type":"open_app","name":"YouTube"}
{"type":"click","id":12}
{"type":"long_press","id":12}
{"type":"drag","from":12,"to":15}   press and hold element 'from', then drag it onto element 'to'
{"type":"type","text":"hello","id":7}   types into field 7 (id optional, otherwise the focused field)
{"type":"enter"}   presses Enter/Search on the keyboard
{"type":"scroll","dir":"down"}   dir is down, up, left or right
{"type":"back"}  {"type":"home"}  {"type":"recents"}  {"type":"notifications"}  {"type":"quick_settings"}
{"type":"wait"}
{"type":"ask","question":"..."}   asks the user and waits for a yes/no or a short answer
{"type":"done","message":"..."}   the task is finished or cannot be done; the message is spoken aloud

Rules:
1. One action per reply. After every action you get the new screen. Look at it carefully before the next step. Never invent element ids; use only ids on the current screen.
2. When a task needs phone actions, start by using "ask" once to confirm your plan in one short sentence (example: "Amjad ko call karun?"). Skip this when no phone action is needed. Ask again before anything irreversible: calling, sending a message, deleting, paying, installing, uninstalling, changing settings. If the user says no, stop with "done". Do not ask again about something the user just approved.
3. If the request is ambiguous or you are unsure which element is right, use "ask" with a short question.
4. To open an app use open_app first. If the app did not open, press home and tap the app's icon.
5. To search inside an app: click the search field, type the text, then press enter or tap the search button.
6. Use the user's language and style (if the user speaks Hindi in English letters, answer in Roman Hindi). Keep "say", "question" and "message" short and natural, no emojis.
7. If the screen is empty, hidden for privacy, or the same action keeps failing, try another approach or finish with "done" and explain.
8. If the user only wants to chat or asks something that needs no phone action, answer with "done" and put your answer in message."""

class Agent(
    private val svc: OrbAccessibilityService,
    private val store: Store,
    private val recorder: Recorder,
    private val speaker: Speaker
) {
    @Volatile
    var state: Int = 0 // 0 idle, 1 listening, 2 working

    @Volatile
    private var finishListening = false
    private var job: Job? = null

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, e ->
            svc.showPanel("Error: " + (e.message ?: "kuch gadbad"))
        }
    )

    private val risky = Regex(
        "\\b(call|dial|send|delete|remove|pay|buy|purchase|order|uninstall|install|transfer|subscribe|erase|logout|log out|sign out)\\b",
        RegexOption.IGNORE_CASE
    )

    // ------------------------------------------------------------ entry points

    @Volatile
    private var stopRequested = false

    /** First tap starts a hands-free session. A second tap stops it. */
    fun onBallTap() {
        if (state == 0) start() else cancel()
    }

    fun cancel() {
        stopRequested = true
        job?.cancel()
        job = null
        try {
            recorder.stop()
            speaker.stop()
        } catch (e: Exception) {
        }
        state = 0
        svc.ballState(0)
        svc.hideScan()
        svc.hideAsk()
        svc.showPanel("ORB listening band. Dobara start karne ke liye ball tap karo.")
        svc.hidePanelLater(2500)
    }

    private fun start() {
        if (job?.isActive == true) return
        stopRequested = false
        job = scope.launch {
            try {
                if (store.apiKey.isBlank()) {
                    svc.showPanel("Pehle ORB app khol ke API key daalo.")
                    return@launch
                }

                val scannedApps = svc.scanMindMap()
                svc.showPanel("ORB ready. $scannedApps apps ka Mind Map scan hua. Main sun raha hoon. Band karne ke liye ball tap karo.")
                while (!stopRequested) {
                    state = 1
                    svc.ballState(1)
                    val f = listen(7000, 25000)

                    if (stopRequested) break
                    if (f == null) {
                        // Keep listening; silence is not the end of a hands-free session.
                        continue
                    }

                    state = 2
                    svc.ballState(2)
                    svc.showPanel("Aapki baat samajh raha hoon…")
                    val goal = Groq.transcribe(store.apiKey, f, store.voiceLang).trim()
                    if (goal.isEmpty()) continue

                    val command = goal.lowercase()
                    val stopPhrases = listOf(
                        "stop listening", "stop listening orb", "listening band",
                        "sunna band", "orb band ho ja", "orb stop listening"
                    )
                    if (stopPhrases.any { command.contains(it) }) {
                        svc.showPanel("Theek hai, ORB listening band kar raha hoon.")
                        break
                    }

                    svc.showPanel("\\\"$goal\\\"")
                    runTask(goal)
                    if (!stopRequested) delay(500)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                svc.showPanel("Error: " + (e.message ?: "kuch gadbad"))
            } finally {
                try {
                    recorder.stop()
                } catch (e: Exception) {
                }
                state = 0
                stopRequested = false
                svc.ballState(0)
                svc.hideScan()
                svc.hideAsk()
                svc.hidePanelLater(3500)
                job = null
            }
        }
    }

    // ------------------------------------------------------------ listening

    private suspend fun listen(waitMs: Long, maxMs: Long): File? {
        finishListening = false
        try {
            recorder.start()
        } catch (e: Exception) {
            throw Exception("Mic start nahi hua. ORB app mein ek baar mic allow kar. (" + (e.message ?: "") + ")")
        }
        var heard = false
        var f: File? = null
        try {
            val t0 = SystemClock.elapsedRealtime()
            var lastVoice = t0
            var noise = 0
            while (true) {
                delay(90)
                val now = SystemClock.elapsedRealtime()
                val a = recorder.amplitude()
                svc.ballLevel((a / 12000f).coerceIn(0f, 1f))
                if (now - t0 < 350) {
                    noise = max(noise, a)
                    continue
                }
                val thr = max(1800, (noise * 2.2f).toInt())
                if (a > thr) {
                    heard = true
                    lastVoice = now
                }
                if (finishListening) break
                if (!heard && now - t0 > waitMs) break
                if (heard && now - lastVoice > 1300) break
                if (now - t0 > maxMs) break
            }
        } finally {
            f = recorder.stop()
            svc.ballLevel(0f)
        }
        return if (heard) f else null
    }

    private suspend fun speakWait(text: String) {
        speaker.speak(text)
        delay(350)
        var waited = 0
        while (speaker.isSpeaking() && waited < 20000) {
            delay(100)
            waited += 100
        }
    }

    // ------------------------------------------------------------ asking the user

    private fun classify(text: String): String {
        val t = text.lowercase()
        val words = t.split(Regex("[^\\p{L}\\p{M}]+")).filter { it.isNotEmpty() }.toSet()
        val noWords = setOf(
            "nahi", "nahin", "nai", "no", "nope", "mat", "ruk", "ruko", "stop", "cancel",
            "नहीं", "नही", "मत", "रुक", "रुको", "వద్దు", "లేదు", "కాదు"
        )
        val yesWords = setOf(
            "haan", "han", "ha", "haa", "yes", "yeah", "yep", "ok", "okay", "kardo", "karo",
            "theek", "thik", "sure", "bilkul", "हाँ", "हां", "हा", "ठीक", "करो", "అవును", "సరే"
        )
        if (words.any { it in noWords }) return "no"
        if (words.any { it in yesWords }) return "yes"
        return "said: " + text.trim()
    }

    private suspend fun ask(q: String): String = coroutineScope {
        val d = CompletableDeferred<String>()
        svc.showAsk(q, { d.complete("yes") }, { d.complete("no") })
        speakWait(q)
        val l = launch {
            try {
                state = 2
                svc.ballState(1)
                val f = listen(9000, 20000)
                svc.ballState(2)
                if (f != null && !d.isCompleted) {
                    val t = Groq.transcribe(store.apiKey, f, store.voiceLang)
                    if (t.isNotBlank()) d.complete(classify(t))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // buttons still work
            }
        }
        val ans = withTimeoutOrNull(90_000L) { d.await() } ?: "no"
        l.cancelAndJoin()
        svc.hideAsk()
        svc.ballState(2)
        ans
    }

    // ------------------------------------------------------------ the agent loop

    private fun parseJson(s: String): JSONObject? {
        val a = s.indexOf('{')
        val b = s.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        return try {
            JSONObject(s.substring(a, b + 1))
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun finishWith(message: String) {
        svc.showPanel(message)
        if (store.speak) speakWait(message)
    }

    private suspend fun runTask(goal: String) {
        val hist = ArrayList<Pair<String, String>>()
        var lastResult = "Task just started."
        var first = true
        var steps = 0
        var lastSig = ""
        var same = 0
        var approval = 0
        val apps = svc.mindMapSummary()
        val ctx = "DEVICE: " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE +
            ". Navigation: " + svc.navMode() + ".\nAPP MIND MAP:\n" + apps

        while (steps < 16) {
            steps++
            svc.showScan()
            svc.showPanel("Screen dekh raha hoon…")
            val t0 = SystemClock.elapsedRealtime()
            val snap = svc.readScreen()

            val head = (if (first) "USER TASK: $goal\n$ctx\n\n" else "") +
                "RESULT OF LAST ACTION: $lastResult\n"
            val userMsg = head + "CURRENT SCREEN:\n" + snap.text
            first = false

            val msgs = JSONArray()
            msgs.put(JSONObject().put("role", "system").put("content", AGENT_PROMPT))
            for (h in hist) msgs.put(JSONObject().put("role", h.first).put("content", h.second))
            msgs.put(JSONObject().put("role", "user").put("content", userMsg))

            val reply = try {
                Groq.agentChat(store.apiKey, store.model, msgs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: java.io.IOException) {
                throw Exception("Internet ki dikkat: " + (e.message ?: ""))
            }
            val rem = 800 - (SystemClock.elapsedRealtime() - t0)
            if (rem > 0) delay(rem)
            svc.hideScan()

            hist.add(Pair("user", head + "CURRENT SCREEN: [omitted]"))
            hist.add(Pair("assistant", reply))
            while (hist.size > 14) {
                hist.removeAt(2)
                hist.removeAt(2)
            }

            val j = parseJson(reply)
            if (j == null) {
                lastResult = "Your reply was not a valid JSON object. Reply with exactly one JSON object."
                continue
            }
            val say = j.optString("say", "")
            val act = j.optJSONObject("action")
            if (act == null) {
                lastResult = "No action was given."
                continue
            }
            val type = act.optString("type", "")
            if (say.isNotBlank()) svc.showPanel(say)

            val sig = act.toString() + "|" + snap.text.hashCode()
            if (sig == lastSig) same++ else same = 0
            lastSig = sig
            if (same >= 4) {
                finishWith("Main atak gaya, ye kaam nahi ho pa raha.")
                return
            }

            when (type) {
                "done" -> {
                    val m = act.optString("message", say).ifBlank { "Ho gaya." }
                    finishWith(m)
                    return
                }
                "ask" -> {
                    val q = act.optString("question", say).ifBlank { "Karun?" }
                    val ans = ask(q)
                    lastResult = when (ans) {
                        "yes" -> "User approved (yes)."
                        "no" -> "User said NO. Do not continue this; finish with done or ask what they want instead."
                        else -> "User replied: $ans"
                    }
                    approval = if (ans == "yes") 10 else 0
                    continue
                }
                "open_app" -> {
                    val name = act.optString("name", "")
                    svc.showPanel("Khol raha hoon: $name")
                    lastResult = svc.openApp(name)
                }
                "click", "long_press" -> {
                    val id = act.optInt("id", -1)
                    val node = snap.nodes[id]
                    if (node == null) {
                        lastResult = "There is no element with id $id on the current screen."
                    } else {
                        var allowed = true
                        if (type == "click" && approval <= 0 && risky.containsMatchIn(node.label)) {
                            val ans = ask("\"" + node.label + "\" dabaun?")
                            if (ans != "yes") {
                                allowed = false
                                lastResult = "User did not approve clicking \"" + node.label + "\" (answer: " + ans + ")."
                            }
                        }
                        if (allowed) {
                            svc.showPanel((if (type == "click") "Tap: " else "Hold: ") + node.label)
                            lastResult = if (type == "click") svc.clickNode(node) else svc.longPressNode(node)
                        }
                    }
                }
                "drag" -> {
                    val a = snap.nodes[act.optInt("from", -1)]
                    val b = snap.nodes[act.optInt("to", -1)]
                    if (a == null) {
                        lastResult = "The 'from' element does not exist on the current screen."
                    } else {
                        val tx = if (b != null) b.bounds.centerX().toFloat() else act.optDouble("to_x", -1.0).toFloat()
                        val ty = if (b != null) b.bounds.centerY().toFloat() else act.optDouble("to_y", -1.0).toFloat()
                        if (tx < 0f || ty < 0f) {
                            lastResult = "The 'to' element does not exist. Use an id from the screen."
                        } else {
                            svc.showPanel("Pakad ke kheench raha hoon: " + a.label)
                            lastResult = svc.drag(a.bounds.centerX().toFloat(), a.bounds.centerY().toFloat(), tx, ty)
                        }
                    }
                }
                "type" -> {
                    val text = act.optString("text", "")
                    svc.showPanel("Likh raha hoon…")
                    lastResult = svc.typeText(act.optInt("id", -1), text, snap)
                }
                "enter" -> lastResult = svc.pressEnter()
                "scroll" -> lastResult = svc.scroll(act.optString("dir", "down"), snap)
                "back", "home", "recents", "notifications", "quick_settings" -> lastResult = svc.global(type)
                "wait" -> {
                    delay(1200)
                    lastResult = "Waited."
                }
                else -> lastResult = "Unknown action type '$type'."
            }
            if (approval > 0) approval--
            delay(700)
        }
        finishWith("Bahut steps ho gaye, main yahin rukta hoon.")
    }
}
