package com.astrax.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import android.util.Base64
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.os.Bundle
import android.provider.Settings
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val Paper = Color(0xFFF7F7F8)
private val Ink = Color(0xFF202123)
private val Green = Color(0xFF10A37F)
private val Muted = Color(0xFF6B7280)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
        }
        setContent {
            AstraApp(
                speak = { text -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "astra_reply") }
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

data class ChatMessage(val text: String, val fromUser: Boolean, val imageBase64: String? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AstraApp(speak: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    var selectedTool by remember { mutableStateOf("AI Brain") }
    var showTools by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var serviceEnabled by remember { mutableStateOf(AstraAccessibilityService.isEnabled()) }
    var pendingVideoFrames by remember { mutableStateOf(emptyList<String>()) }
    val context = LocalContext.current
    var messages by remember {
        mutableStateOf(loadChat(context).ifEmpty { listOf(ChatMessage("Hi! I'm Astra x. What would you like to work on today?", false)) })
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(messages) { saveChat(context, messages) }
    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) serviceEnabled = AstraAccessibilityService.isEnabled()
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val frames = withContext(Dispatchers.IO) { extractVideoFrames(context, uri) }
            pendingVideoFrames = frames
            selectedTool = "Video Analysis"
            if (frames.isEmpty()) messages = messages + ChatMessage("I couldn't read frames from that video. Try another video file.", false)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!spoken.isNullOrEmpty()) input = spoken.first()
    }

    MaterialTheme(colorScheme = lightColorScheme(
        primary = Green, background = Paper, surface = Color.White,
        onBackground = Ink, onSurface = Ink
    )) {
        Scaffold(
            containerColor = Paper,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Astra x", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text(selectedTool, color = Muted, fontSize = 11.sp)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { showTools = !showTools }) {
                            Icon(Icons.Default.Menu, contentDescription = "Open tools")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            messages = listOf(ChatMessage("New chat started. What can I help with?", false))
                        }) { Icon(Icons.Default.Add, contentDescription = "New chat") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper)
                )
            },
            bottomBar = {
                Composer(
                    value = input,
                    onValueChange = { input = it },
                    onSend = {
                        val prompt = input.trim()
                        if (prompt.isNotEmpty() && !busy) {
                            messages = messages + ChatMessage(prompt, true)
                            input = ""
                            busy = true
                            scope.launch {
                                try {
                                    if (selectedTool == "Image Studio") {
                                        val generated = AstraApi.service.generateImage(ImageRequest(prompt))
                                        messages = messages + ChatMessage("Generated image", false, generated.image_base64)
                                    } else if (selectedTool == "Device Control" && localDeviceAction(prompt) != null) {
                                        val action = localDeviceAction(prompt)!!
                                        val ok = AstraAccessibilityService.performAllowedAction(action)
                                        serviceEnabled = AstraAccessibilityService.isEnabled()
                                        val label = when (action) {
                                            "BACK" -> "Back"
                                            "HOME" -> "Home"
                                            "NOTIFICATIONS" -> "Notifications"
                                            else -> "Quick settings"
                                        }
                                        messages = messages + ChatMessage(
                                            if (ok) "${label} action sent to Android." else "Device control is not enabled. Tap Enable device controls below, then enable Astra x in Android Accessibility settings.",
                                            false
                                        )
                                    } else {
                                        val history = messages.dropLast(1).takeLast(20).map { ChatTurn(if (it.fromUser) "user" else "assistant", it.text) }
                                        val reply = AstraApi.service.chat(ChatRequest(prompt, selectedTool, images = if (selectedTool == "Video Analysis") pendingVideoFrames else emptyList(), history = history)).reply
                                        pendingVideoFrames = emptyList()
                                        messages = messages + ChatMessage(reply, false)
                                    }
                                } catch (e: Exception) {
                                    messages = messages + ChatMessage(
                                        "I couldn't complete that request. Check the backend URL, server logs, provider access and billing. (${e.localizedMessage ?: "Connection error"})",
                                        false
                                    )
                                }
                                busy = false
                            }
                        }
                    },
                    onAttach = { selectedTool = "Video Analysis"; videoLauncher.launch(arrayOf("video/*")) },
                    onVoice = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Astra x")
                        }
                        try { speechLauncher.launch(intent) } catch (_: Exception) { }
                    }
                )
            }
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (showTools) ToolPanel(selectedTool) {
                    selectedTool = it
                    showTools = false
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (selectedTool == "Video Analysis" && pendingVideoFrames.isNotEmpty()) {
                        Text("Video ready: " + pendingVideoFrames.size + " frames sampled. Add a question and send.", modifier = Modifier.padding(14.dp), fontSize = 12.sp, color = Green)
                    }
                    if (selectedTool == "Device Control") {
                        Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text("Supported actions: go back, go home, show notifications, open quick settings.", fontSize = 12.sp, color = Muted)
                                if (!serviceEnabled) {
                                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                                        Icon(Icons.Default.Settings, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Enable device controls")
                                    }
                                } else {
                                    Text("Astra x device controls are enabled.", color = Green, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    if (messages.size == 1) WelcomePanel { selectedTool = it }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(messages) { MessageBubble(it, onSpeak = { speak(it.text) }) }
                        if (busy) item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Astra x is thinking…", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WelcomePanel(onTool: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(58.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text("✦", color = Green, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Text("What can I help with?", fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("Ask, create, learn, or build something.", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(22.dp))
        val cards = listOf(
            Triple("AI Coding", "Build apps and solve bugs", Icons.Default.Code),
            Triple("Image Studio", "Create visual ideas", Icons.Default.Image),
            Triple("Deep Research", "Explore a topic", Icons.Default.Search),
            Triple("Voice Assistant", "Speak with Astra x", Icons.Default.Mic)
        )
        cards.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (title, subtitle, icon) ->
                    Card(
                        modifier = Modifier.weight(1f).padding(bottom = 10.dp).clickable { onTool(title) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Icon(icon, contentDescription = null, tint = Green)
                            Spacer(Modifier.height(10.dp))
                            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(subtitle, color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage, onSpeak: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        if (!message.fromUser) {
            Box(Modifier.size(30.dp).background(Green, CircleShape), contentAlignment = Alignment.Center) {
                Text("✦", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(9.dp))
        }
        Column(Modifier.widthIn(max = 290.dp)) {
            Surface(
                color = if (message.fromUser) Color(0xFFE8E8EB) else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(message.text, fontSize = 14.sp, lineHeight = 21.sp)
                    message.imageBase64?.let { encoded ->
                        val bitmap = remember(encoded) {
                            try {
                                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            } catch (_: Exception) { null }
                        }
                        bitmap?.let {
                            Spacer(Modifier.height(8.dp))
                            Image(
                                bitmap = it,
                                contentDescription = "Generated image",
                                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }
            }
            if (!message.fromUser && message.imageBase64 == null) {
                TextButton(onClick = onSpeak, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.VolumeUp, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Read aloud", fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun Composer(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit, onAttach: () -> Unit, onVoice: () -> Unit) {
    Surface(color = Paper, shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onAttach) {
                Icon(Icons.Default.AttachFile, contentDescription = "Attach video for analysis", tint = Muted)
            }
            IconButton(onClick = onVoice) {
                Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = Muted)
            }
            TextField(
                value = value, onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message Astra x…", color = Muted, fontSize = 14.sp) },
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                ),
                maxLines = 4
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onSend, modifier = Modifier.background(Green, CircleShape).size(44.dp)) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}

@Composable
fun ToolPanel(selected: String, onSelect: (String) -> Unit) {
    val tools = listOf(
        "AI Brain" to Icons.Default.AutoAwesome,
        "Voice Assistant" to Icons.Default.Mic,
        "Image Studio" to Icons.Default.Palette,
        "Video Analysis" to Icons.Default.Movie,
        "AI Coding" to Icons.Default.Code,
        "3D Studio" to Icons.Default.ViewInAr,
        "Device Control" to Icons.Default.PhoneAndroid,
        "Deep Research" to Icons.Default.TravelExplore
    )
    Column(Modifier.width(190.dp).fillMaxHeight().background(Color.White).padding(10.dp)) {
        Text("Explore tools", Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
        tools.forEach { (name, icon) ->
            Row(
                Modifier.fillMaxWidth()
                    .background(if (selected == name) Color(0xFFEAF6F2) else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable { onSelect(name) }.padding(11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = if (selected == name) Green else Muted, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Text(name, fontSize = 12.sp, fontWeight = if (selected == name) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
internal fun localDeviceAction(prompt: String): String? = when (prompt.trim().lowercase(Locale.ROOT)) {
    "go back", "press back" -> "BACK"
    "go home", "press home" -> "HOME"
    "show notifications", "open notifications" -> "NOTIFICATIONS"
    "open quick settings", "show quick settings" -> "QUICK_SETTINGS"
    else -> null
}

private fun loadChat(context: Context): List<ChatMessage> {
    return try {
        val raw = context.getSharedPreferences("astra_chat", Context.MODE_PRIVATE).getString("messages", "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            ChatMessage(item.optString("text"), item.optBoolean("fromUser"), item.optString("imageBase64").takeIf { it.isNotEmpty() })
        }.takeLast(80)
    } catch (_: Exception) { emptyList() }
}

private fun saveChat(context: Context, messages: List<ChatMessage>) {
    try {
        val array = JSONArray()
        messages.takeLast(50).forEach { message ->
            array.put(JSONObject().put("text", message.text.take(4000)).put("fromUser", message.fromUser).put("imageBase64", ""))
        }
        context.getSharedPreferences("astra_chat", Context.MODE_PRIVATE).edit().putString("messages", array.toString()).apply()
    } catch (_: Exception) { }
}

private fun extractVideoFrames(context: Context, uri: Uri): List<String> {
    val retriever = MediaMetadataRetriever()
    val frames = mutableListOf<String>()
    try {
        retriever.setDataSource(context, uri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return emptyList()
        if (durationMs <= 0L) return emptyList()
        val samplePoints = listOf(10L, 35L, 65L, 90L)
        for (percent in samplePoints) {
            val timeUs = durationMs * percent * 1000L / 100L
            val original = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
            val scale = minOf(1f, 960f / maxOf(original.width, original.height).toFloat())
            val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(
                original, (original.width * scale).toInt().coerceAtLeast(1),
                (original.height * scale).toInt().coerceAtLeast(1), true
            ) else original
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 68, output)
            frames.add("data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP))
            if (bitmap !== original) bitmap.recycle()
            original.recycle()
        }
    } catch (_: Exception) {
        return emptyList()
    } finally {
        try { retriever.release() } catch (_: Exception) { }
    }
    return frames
}
