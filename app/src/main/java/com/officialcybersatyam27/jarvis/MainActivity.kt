package com.officialcybersatyam27.jarvis

import android.Manifest
import android.app.Application
import android.content.*
import android.os.*
import android.provider.Settings
import android.speech.*
import android.speech.tts.TextToSpeech
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.security.crypto.*
import kotlinx.coroutines.*

class Jarvis(app: Application) : AndroidViewModel(app) {
    private val memory = Memory(app)
    val prefs = EncryptedSharedPreferences.create(app, "secure",
        MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    var items by mutableStateOf(memory.all())
    var status by mutableStateOf("Idle")
    var draft by mutableStateOf("")
    private val tts: TextToSpeech = TextToSpeech(app) {}

    fun hush() { tts.stop(); if (status != "Thinking") status = "Idle" }
    private fun reply(t: String) { draft = t; status = "Idle"; tts.speak(t.take(3500), TextToSpeech.QUEUE_FLUSH, null, "j") }
    fun delete(id: Long) { memory.delete(id); items = memory.all() }
    fun clear() { memory.clear(); items = memory.all() }
    fun export() = memory.export()
    fun restore(s: String) { runCatching { memory.restore(s) }.onFailure { draft = "Invalid backup." }; items = memory.all() }

    private fun command(q: String): String? {
        val app = getApplication<Application>()
        val l = q.lowercase().trim()
        fun start(i: Intent) = runCatching { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (l.startsWith("remember ")) return if (memory.add("memory", q.trim().drop(9))) "Saved to memory." else "I could not save that."
        if (l == "battery") return "Battery is at ${app.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} percent."
        if (l == "open settings") return if (start(Intent(Settings.ACTION_SETTINGS))) "Opening settings." else "Settings unavailable."
        if (l.startsWith("open ")) {
            val pm = app.packageManager
            val found = listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER)
                .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
                .firstOrNull { it.loadLabel(pm).toString().equals(l.drop(5), true) } ?: return "I found no app named ${l.drop(5)}."
            val name = found.activityInfo
            return if (start(Intent(Intent.ACTION_MAIN).setClassName(name.packageName, name.name))) "Opening it." else "Could not open it."
        }
        return null
    }

    fun send(q: String) {
        if (q.isBlank() || status == "Thinking") return
        hush()
        command(q)?.let { items = memory.all(); reply(it); return }
        val key = prefs.getString("key", "")!!
        if (key.isBlank()) { draft = "Add your Gemini API key in Settings."; return }
        status = "Thinking"; draft = "…"
        val all = memory.all()
        val system = "You are JARVIS, created by OFFICIAL_cyber_satyam27. Owner profile: ${prefs.getString("profile", OWNER)}\nSaved memories: " +
            all.filter { it.role == "memory" }.joinToString("; ") { it.text } +
            "\nSay when you are unsure. Never claim to have saved something or performed a device action."
        val model = prefs.getString("model", "gemini-flash-latest")!!
        viewModelScope.launch {
            try {
                val a = withContext(Dispatchers.IO) {
                    Gemini.ask(key, model, system, all.filter { it.role != "memory" }.takeLast(20), q) { draft = it }
                }
                memory.add("user", q); memory.add("model", a); items = memory.all(); reply(a); draft = ""
            } catch (e: Exception) { draft = e.message ?: "Network error."; status = "Idle" }
        }
    }
    override fun onCleared() { tts.shutdown() }
}

class MainActivity : ComponentActivity() {
    private val vm: Jarvis by viewModels()
    private var ear: SpeechRecognizer? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) listen() }

    private fun listen() {
        vm.hush()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0) return permission.launch(Manifest.permission.RECORD_AUDIO)
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { vm.draft = "Speech recognition is unavailable here."; return }
        ear?.destroy()
        ear = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle) { vm.status = "Idle"; b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(vm::send) }
                override fun onError(e: Int) { vm.status = "Idle"; vm.draft = "I didn't catch that." }
                override fun onReadyForSpeech(b: Bundle?) { vm.status = "Listening" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(b: Bundle?) {}
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
        }
    }
    override fun onDestroy() { ear?.destroy(); super.onDestroy() }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent {
            MaterialTheme(darkColorScheme(primary = Color(0xFF00C8FF), background = Color(0xFF020817))) {
                Surface(Modifier.fillMaxSize()) { Box(Modifier.safeDrawingPadding().padding(16.dp)) { Screen() } }
            }
        }
    }

    @Composable fun Screen() {
        var page by remember { mutableStateOf("home") }
        var input by remember { mutableStateOf("") }
        BackHandler(page != "home") { page = "home" }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row { listOf("home", "hologram", "character", "memory", "settings").forEach { p -> TextButton({ page = p }) { Text(p.uppercase()) } } }
            when (page) {
                "hologram" -> { Orb(Modifier.weight(1f).fillMaxWidth()); Text(vm.status); Button({ page = "home" }) { Text("Exit") } }
                "character" -> {
                    Text("JARVIS 3D CHARACTER", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    Text("Interactive model • OFFICIAL_cyber_satyam27")
                    CharacterViewer(Modifier.weight(1f).fillMaxWidth())
                    Button({ page = "home" }) { Text("Back to JARVIS") }
                }
                "settings" -> SettingsPage()
                "memory" -> MemoryPage()
                else -> {
                    Image(
                        painter = painterResource(R.drawable.jarvis_avatar),
                        contentDescription = "JARVIS owner avatar",
                        modifier = Modifier.size(112.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Orb(Modifier.size(112.dp))
                    Text("Welcome back, Sir. JARVIS is online.")
                    Text(vm.status, color = MaterialTheme.colorScheme.primary)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
                        if (vm.draft.isNotEmpty()) item { Text("JARVIS: ${vm.draft}") }
                        items(vm.items.filter { it.role != "memory" }.reversed()) { Text((if (it.role == "user") "You: " else "JARVIS: ") + it.text, Modifier.padding(4.dp)) }
                    }
                    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("Ask, or: open …, battery, remember …") })
                    Row {
                        Button({ vm.send(input); input = "" }) { Text("Send") }
                        TextButton({ listen() }) { Text("Speak") }
                        TextButton({ vm.hush() }) { Text("Stop voice") }
                    }
                    Text("Created by OFFICIAL_cyber_satyam27", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    @Composable fun Orb(m: Modifier) {
        val t = rememberInfiniteTransition(label = "orb")
        val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (vm.status == "Idle") 8000 else 1500, easing = LinearEasing)), label = "a")
        val c = MaterialTheme.colorScheme.primary
        Canvas(m) {
            val r = size.minDimension / 2
            drawCircle(c.copy(alpha = .3f), r * .3f)
            for (i in 1..3) {
                val q = r * (.3f + i * .2f)
                drawArc(c, a * i * (if (i == 2) -1 else 1), 250f, false, center - Offset(q, q), Size(q * 2, q * 2), style = Stroke(3.dp.toPx()))
            }
        }
    }

    @Composable fun SettingsPage() {
        var key by remember { mutableStateOf("") }
        var model by remember { mutableStateOf(vm.prefs.getString("model", "gemini-flash-latest")!!) }
        var profile by remember { mutableStateOf(vm.prefs.getString("profile", OWNER)!!) }
        LazyColumn { item {
            OutlinedTextField(key, { key = it }, label = { Text("New Gemini API key") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            OutlinedTextField(model, { model = it }, label = { Text("Model") })
            OutlinedTextField(profile, { profile = it }, label = { Text("Owner profile") })
            Button({
                val e = vm.prefs.edit().putString("model", model.trim()).putString("profile", profile)
                if (key.isNotBlank()) e.putString("key", key.trim())
                e.apply(); key = ""; vm.draft = "Settings saved."
            }) { Text("Save") }
            Text("JARVIS 0.1 · OFFICIAL_cyber_satyam27\nhttps://github.com/OFFICIALcybersatyam27")
        } }
    }

    @Composable fun MemoryPage() {
        var find by remember { mutableStateOf("") }
        var backup by remember { mutableStateOf("") }
        OutlinedTextField(find, { find = it }, label = { Text("Search") })
        OutlinedTextField(backup, { backup = it }, label = { Text("Paste backup to restore") }, maxLines = 2)
        Row {
            TextButton({ vm.restore(backup); backup = "" }) { Text("Restore") }
            TextButton({ startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.export()), "Export")) }) { Text("Export") }
            TextButton({ vm.clear() }) { Text("Erase all") }
        }
        LazyColumn { items(vm.items.filter { it.text.contains(find, true) }) { m ->
            Row { Text("${m.role}: ${m.text}", Modifier.weight(1f)); TextButton({ vm.delete(m.id) }) { Text("Delete") } }
        } }
    }
}
