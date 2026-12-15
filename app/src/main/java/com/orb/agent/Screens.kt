package com.orb.agent

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

// ---------- small drawn icons ----------

@Composable
fun MicIcon(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.36f, h * 0.04f),
            size = Size(w * 0.28f, h * 0.5f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawArc(
            color, 0f, 180f, false,
            topLeft = Offset(w * 0.2f, h * 0.24f),
            size = Size(w * 0.6f, h * 0.5f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        drawLine(color, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.94f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.34f, h * 0.94f), Offset(w * 0.66f, h * 0.94f), sw, StrokeCap.Round)
    }
}

@Composable
fun SendIcon(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawLine(color, Offset(w * 0.5f, h * 0.88f), Offset(w * 0.5f, h * 0.16f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.2f, h * 0.46f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.8f, h * 0.46f), sw, StrokeCap.Round)
    }
}

@Composable
fun SpeakerIcon(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path()
        p.moveTo(w * 0.08f, h * 0.38f)
        p.lineTo(w * 0.28f, h * 0.38f)
        p.lineTo(w * 0.5f, h * 0.18f)
        p.lineTo(w * 0.5f, h * 0.82f)
        p.lineTo(w * 0.28f, h * 0.62f)
        p.lineTo(w * 0.08f, h * 0.62f)
        p.close()
        drawPath(p, color)
        drawArc(
            color, -40f, 80f, false,
            topLeft = Offset(w * 0.36f, h * 0.3f),
            size = Size(w * 0.4f, h * 0.4f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
        )
        drawArc(
            color, -50f, 100f, false,
            topLeft = Offset(w * 0.28f, h * 0.14f),
            size = Size(w * 0.6f, h * 0.72f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun MenuIcon(color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = h * 0.09f
        drawLine(color, Offset(w * 0.12f, h * 0.28f), Offset(w * 0.88f, h * 0.28f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.12f, h * 0.5f), Offset(w * 0.68f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.12f, h * 0.72f), Offset(w * 0.88f, h * 0.72f), sw, StrokeCap.Round)
    }
}

// ---------- reusable pieces ----------

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    password: Boolean = false
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Pal.bg1)
            .border(1.dp, Pal.mid.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(hint, color = Pal.light.copy(alpha = 0.4f), fontSize = 15.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Pal.light, fontSize = 15.sp),
            cursorBrush = SolidColor(Pal.light),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun PillButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(if (enabled) Pal.light else Pal.mid.copy(alpha = 0.5f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Pal.bg0, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun LangChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Pal.light else Pal.bg1)
            .border(1.dp, Pal.mid.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) Pal.bg0 else Pal.light, fontSize = 13.sp)
    }
}

@Composable
fun MenuRow(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 14.dp)
    ) {
        Text(label, color = Pal.light, fontSize = 17.sp)
    }
}

@Composable
fun Bubble(m: Msg, index: Int, onSpeak: () -> Unit, onLong: () -> Unit) {
    val press = Modifier.pointerInput(index, m.text) {
        detectTapGestures(onLongPress = { onLong() })
    }
    when (m.role) {
        "user" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Pal.mid)
                    .then(press)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(m.text, color = Pal.light, fontSize = 16.sp)
            }
        }
        "error" -> Text("\u26A0 " + m.text, color = Color(0xFFF2A7B8), fontSize = 14.sp, modifier = press)
        else -> Column {
            Text(m.text, color = Pal.light, fontSize = 16.sp, lineHeight = 23.sp, modifier = press)
            Box(
                Modifier
                    .padding(top = 2.dp)
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSpeak),
                contentAlignment = Alignment.Center
            ) {
                SpeakerIcon(Pal.light.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
fun Thinking() {
    val t = rememberInfiniteTransition(label = "think")
    val a by t.animateFloat(
        0.3f, 1f,
        infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "a"
    )
    Text("soch raha hoon\u2026", color = Pal.light.copy(alpha = a), fontSize = 15.sp)
}

// ---------- API key gate ----------

@Composable
fun KeyGate(onSave: (String) -> Unit) {
    var t by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .padding(28.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "ORB ko dimaag chahiye",
            color = Pal.light, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Apni Groq API key daal. Bina key ke main aage nahi badh sakta. Key sirf tere phone mein rehti hai.",
            color = Pal.light.copy(alpha = 0.75f), fontSize = 14.sp, textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(18.dp))
        Field(t, { t = it }, "gsk_...", password = true)
        Spacer(Modifier.height(14.dp))
        PillButton("Shuru karo", enabled = t.trim().length > 10) { onSave(t.trim()) }
        Spacer(Modifier.height(12.dp))
        Text(
            "Free key: console.groq.com, phir API Keys",
            color = Pal.light.copy(alpha = 0.5f), fontSize = 12.sp, textAlign = TextAlign.Center
        )
    }
}

// ---------- drawer ----------

@Composable
fun DrawerContent(
    chats: List<Chat>,
    currentId: String?,
    store: Store,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
    onDelete: (String) -> Unit,
    onKeyChanged: (String) -> Unit
) {
    var keyText by remember { mutableStateOf(store.apiKey) }
    var modelText by remember { mutableStateOf(store.model) }
    var speak by remember { mutableStateOf(store.speak) }
    var saved by remember { mutableStateOf(false) }
    var lang by remember { mutableStateOf(store.voiceLang) }
    var roman by remember { mutableStateOf(store.roman) }
    var ball by remember { mutableStateOf(store.ball) }
    var accOn by remember { mutableStateOf(OrbAccessibilityService.instance != null) }
    val dctx = LocalContext.current
    LaunchedEffect(Unit) {
        while (true) {
            accOn = OrbAccessibilityService.instance != null
            delay(1000)
        }
    }

    ModalDrawerSheet(
        modifier = Modifier.width(310.dp),
        drawerContainerColor = Pal.bg0,
        drawerContentColor = Pal.light
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .padding(16.dp)
        ) {
            Text("ORB", color = Pal.light, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Pal.mid)
                    .clickable(onClick = onNew)
                    .padding(vertical = 12.dp, horizontal = 14.dp)
            ) {
                Text("+  Nayi chat", color = Pal.light, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(14.dp))
            Text("Chats", color = Pal.light.copy(alpha = 0.55f), fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))

            Box(Modifier.weight(1f)) {
                if (chats.isEmpty()) {
                    Text("Abhi koi chat nahi", color = Pal.light.copy(alpha = 0.4f), fontSize = 14.sp)
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(chats, key = { it.id }) { c ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (c.id == currentId) Pal.bg1 else Color.Transparent)
                                    .clickable { onOpen(c.id) }
                                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    c.title, color = Pal.light, fontSize = 15.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clickable { onDelete(c.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("\u2715", color = Pal.light.copy(alpha = 0.5f), fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Pal.mid.copy(alpha = 0.5f)))
            Spacer(Modifier.height(12.dp))
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            Text("Phone control", color = Pal.light.copy(alpha = 0.55f), fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                if (accOn) "Accessibility: ON" else "Accessibility: OFF. Settings mein ORB ko ON kar.",
                color = if (accOn) Pal.light else Pal.light.copy(alpha = 0.7f),
                fontSize = 14.sp
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Pal.bg1)
                    .border(1.dp, Pal.mid.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .clickable {
                        val it2 = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        it2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        dctx.startActivity(it2)
                    }
                    .padding(vertical = 12.dp, horizontal = 14.dp)
            ) {
                Text("Accessibility settings kholo", color = Pal.light, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Floating ball", color = Pal.light, fontSize = 15.sp)
                    Text(
                        "ON karo. Ball par ek tap = hands-free listening; dobara tap = stop.",
                        color = Pal.light.copy(alpha = 0.55f),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = ball,
                    onCheckedChange = {
                        ball = it
                        store.ball = it
                        OrbAccessibilityService.instance?.refreshBall()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Pal.bg0,
                        checkedTrackColor = Pal.light,
                        uncheckedThumbColor = Pal.light,
                        uncheckedTrackColor = Pal.bg1,
                        uncheckedBorderColor = Pal.mid
                    )
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("API key (Groq)", color = Pal.light.copy(alpha = 0.55f), fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Field(keyText, { keyText = it; saved = false }, "gsk_...", password = true)
            Spacer(Modifier.height(10.dp))
            Text("Model", color = Pal.light.copy(alpha = 0.55f), fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Field(modelText, { modelText = it; saved = false }, DEFAULT_MODEL)
            Spacer(Modifier.height(10.dp))
            Text("Bolne ki bhasha (mic)", color = Pal.light.copy(alpha = 0.55f), fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LangChip("Auto", lang == "auto") { lang = "auto"; store.voiceLang = "auto" }
                LangChip("Hindi", lang == "hi") { lang = "hi"; store.voiceLang = "hi" }
                LangChip("English", lang == "en") { lang = "en"; store.voiceLang = "en" }
                LangChip("Telugu", lang == "te") { lang = "te"; store.voiceLang = "te" }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Hindi text Roman mein", color = Pal.light, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = roman,
                    onCheckedChange = { roman = it; store.roman = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Pal.bg0,
                        checkedTrackColor = Pal.light,
                        uncheckedThumbColor = Pal.light,
                        uncheckedTrackColor = Pal.bg1,
                        uncheckedBorderColor = Pal.mid
                    )
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Awaaz mein jawab", color = Pal.light, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = speak,
                    onCheckedChange = { speak = it; store.speak = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Pal.bg0,
                        checkedTrackColor = Pal.light,
                        uncheckedThumbColor = Pal.light,
                        uncheckedTrackColor = Pal.bg1,
                        uncheckedBorderColor = Pal.mid
                    )
                )
            }
            Spacer(Modifier.height(10.dp))
            PillButton(if (saved) "Save ho gaya" else "Save karo") {
                store.model = modelText
                store.speak = speak
                onKeyChanged(keyText)
                saved = true
            }
            }
        }
    }
}

// ---------- chat screen ----------

@Composable
fun ChatScreen(
    chat: Chat?,
    input: String,
    onInput: (String) -> Unit,
    busy: Boolean,
    listening: Boolean,
    transcribing: Boolean,
    level: Float,
    status: String,
    editing: Boolean,
    onCancelEdit: () -> Unit,
    onSpeak: (String) -> Unit,
    onCopy: (String) -> Unit,
    onEdit: (Int, String) -> Unit,
    onMenu: () -> Unit,
    onSend: (String) -> Unit,
    onMic: () -> Unit
) {
    var menuIdx by remember { mutableStateOf<Int?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
        ) {
            // top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMenu),
                    contentAlignment = Alignment.Center
                ) { MenuIcon(Pal.light) }
                Spacer(Modifier.width(6.dp))
                Column {
                    Text("ORB", color = Pal.light, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp)
                    if (status.isNotEmpty()) {
                        Text(status, color = Pal.light.copy(alpha = 0.6f), fontSize = 12.sp)
                    }
                }
            }

            // messages
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val msgs = chat?.msgs ?: emptyList()
                if (msgs.isEmpty()) {
                    Text(
                        "Bol boss, kya kaam hai?",
                        color = Pal.light.copy(alpha = 0.85f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.align(BiasAlignment(0f, 0.45f))
                    )
                } else {
                    val list = rememberLazyListState()
                    val count = msgs.size + (if (busy) 1 else 0)
                    LaunchedEffect(count) {
                        if (count > 0) list.animateScrollToItem(count - 1)
                    }
                    LazyColumn(
                        state = list,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(msgs) { i, m -> Bubble(m, i, { onSpeak(m.text) }) { menuIdx = i } }
                        if (busy) {
                            item { Thinking() }
                        }
                    }
                }
            }

            // edit banner
            if (editing) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Message edit ho raha hai",
                        color = Pal.light.copy(alpha = 0.7f), fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .size(36.dp)
                            .clickable(onClick = onCancelEdit),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("\u2715", color = Pal.light.copy(alpha = 0.7f), fontSize = 14.sp)
                    }
                }
            }

            // input bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Pal.bg1.copy(alpha = 0.94f))
                        .border(1.dp, Pal.mid.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
                        .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        if (input.isEmpty()) {
                            Text(
                                if (listening) "Sun raha hoon, bol\u2026" else "Kuch bhi pooch\u2026",
                                color = Pal.light.copy(alpha = 0.5f), fontSize = 16.sp
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = onInput,
                            maxLines = 5,
                            textStyle = TextStyle(color = Pal.light, fontSize = 16.sp),
                            cursorBrush = SolidColor(Pal.light),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    if (input.isBlank() || listening || transcribing) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .graphicsLayer {
                                    val s = if (listening) 1f + level * 0.25f else 1f
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(if (listening) Pal.light else Pal.mid)
                                .clickable(onClick = onMic),
                            contentAlignment = Alignment.Center
                        ) {
                            if (transcribing) {
                                Text("\u2026", color = Pal.light, fontSize = 20.sp)
                            } else if (listening) {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Pal.bg0)
                                )
                            } else {
                                MicIcon(Pal.light)
                            }
                        }
                    } else {
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Pal.light)
                                .clickable { onSend(input) },
                            contentAlignment = Alignment.Center
                        ) { SendIcon(Pal.bg0) }
                    }
                }
            }
        }

        // long-press menu (copy / edit)
        val mi = menuIdx
        val target = if (mi != null) chat?.msgs?.getOrNull(mi) else null
        if (mi != null && target != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable { menuIdx = null },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(Pal.bg0)
                        .border(1.dp, Pal.mid, RoundedCornerShape(22.dp))
                        .padding(8.dp)
                ) {
                    MenuRow("Copy karo") {
                        onCopy(target.text)
                        menuIdx = null
                    }
                    if (target.role == "user") {
                        MenuRow("Edit karo") {
                            onEdit(mi, target.text)
                            menuIdx = null
                        }
                    }
                    MenuRow("Rehne de") { menuIdx = null }
                }
            }
        }
    }
}

// ---------- the app ----------

@Composable
fun OrbApp(store: Store, recorder: Recorder, speaker: Speaker) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(store.apiKey) }
    val chats = remember { mutableStateListOf<Chat>().apply { addAll(store.loadChats()) } }
    var currentId by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var level by remember { mutableStateOf(0f) }
    var editIdx by remember { mutableStateOf<Int?>(null) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    DisposableEffect(Unit) {
        speaker.onState = { speaking = it }
        onDispose { speaker.onState = null }
    }

    LaunchedEffect(listening) {
        while (listening) {
            level = (recorder.amplitude() / 12000f).coerceIn(0f, 1f)
            delay(80)
        }
        level = 0f
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_STOP) {
                if (listening) {
                    recorder.stop()
                    listening = false
                }
                speaker.stop()
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val current = chats.firstOrNull { it.id == currentId }

    fun toast(s: String) {
        Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    }

    fun copyText(text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ORB", text))
        toast("Copy ho gaya")
    }

    fun append(id: String, m: Msg) {
        val i = chats.indexOfFirst { it.id == id }
        if (i >= 0) {
            chats[i] = chats[i].copy(msgs = chats[i].msgs + m, updated = System.currentTimeMillis())
            store.saveChats(chats.toList())
        }
    }

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || busy) return
        var id = currentId
        if (id == null) {
            id = UUID.randomUUID().toString()
            chats.add(0, Chat(id, t.take(28), emptyList(), System.currentTimeMillis()))
            currentId = id
        }
        val cid: String = id
        val ei = editIdx
        if (ei != null) {
            val ci = chats.indexOfFirst { it.id == cid }
            if (ci >= 0) {
                chats[ci] = chats[ci].copy(msgs = chats[ci].msgs.take(ei))
            }
            editIdx = null
        }
        input = ""
        speaker.stop()
        append(cid, Msg("user", t))
        busy = true
        scope.launch {
            try {
                val hist = chats.firstOrNull { it.id == cid }?.msgs ?: emptyList()
                val reply = Groq.chat(store.apiKey, store.model, hist)
                append(cid, Msg("assistant", reply))
                if (store.speak) speaker.speak(reply)
            } catch (e: java.io.IOException) {
                append(cid, Msg("error", "Internet ya connection ki dikkat: " + (e.message ?: "")))
            } catch (e: Exception) {
                append(cid, Msg("error", e.message ?: "Kuch gadbad ho gayi"))
            } finally {
                busy = false
            }
        }
    }

    fun startRec() {
        speaker.stop()
        try {
            recorder.start()
            listening = true
        } catch (e: Exception) {
            toast("Mic start nahi hua: " + (e.message ?: ""))
        }
    }

    fun stopAndSend() {
        listening = false
        val f = recorder.stop()
        if (f == null) {
            toast("Awaaz record nahi hui, dobara try kar")
            return
        }
        transcribing = true
        scope.launch {
            try {
                val t = Groq.transcribe(store.apiKey, f, store.voiceLang)
                if (t.isBlank()) {
                    toast("Kuch sunai nahi diya")
                } else {
                    var out = t
                    if (store.roman && t.any { it in '\u0900'..'\u097F' }) {
                        out = try {
                            Groq.romanize(store.apiKey, store.model, t)
                        } catch (e: Exception) {
                            t
                        }
                    }
                    input = if (input.isBlank()) out else input.trimEnd() + " " + out
                }
            } catch (e: Exception) {
                toast(e.message ?: "Transcript nahi ho paya")
            } finally {
                transcribing = false
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRec() else toast("Mic ki permission chahiye")
    }

    fun onMicTap() {
        if (busy || transcribing) return
        if (listening) {
            stopAndSend()
        } else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startRec()
        } else {
            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val energy = when {
        listening -> 0.35f + level * 0.65f
        busy || transcribing -> 0.55f
        speaking -> 0.7f
        else -> 0.05f
    }
    val status = when {
        listening -> "sun raha hoon\u2026"
        transcribing -> "likh raha hoon\u2026"
        busy -> "soch raha hoon\u2026"
        speaking -> "bol raha hoon\u2026"
        else -> ""
    }
    val showOrb = key.isBlank() || current == null || current.msgs.isEmpty()

    Box(Modifier.fillMaxSize()) {
        TechBackground(energy, if (showOrb) 1f else 0f)
        if (key.isBlank()) {
            KeyGate(onSave = { k ->
                store.apiKey = k
                key = store.apiKey
            })
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = Color.Black.copy(alpha = 0.5f),
                drawerContent = {
                    DrawerContent(
                        chats = chats,
                        currentId = currentId,
                        store = store,
                        onOpen = { id ->
                            editIdx = null
                            currentId = id
                            scope.launch { drawerState.close() }
                        },
                        onNew = {
                            editIdx = null
                            currentId = null
                            scope.launch { drawerState.close() }
                        },
                        onDelete = { id ->
                            chats.removeAll { it.id == id }
                            if (currentId == id) currentId = null
                            store.saveChats(chats.toList())
                        },
                        onKeyChanged = { k ->
                            store.apiKey = k
                            key = store.apiKey
                        }
                    )
                }
            ) {
                ChatScreen(
                    chat = current,
                    input = input,
                    onInput = { input = it },
                    busy = busy,
                    listening = listening,
                    transcribing = transcribing,
                    level = level,
                    status = status,
                    editing = editIdx != null,
                    onCancelEdit = {
                        editIdx = null
                        input = ""
                    },
                    onSpeak = { t -> if (speaking) speaker.stop() else speaker.speak(t) },
                    onCopy = { copyText(it) },
                    onEdit = { i, text ->
                        editIdx = i
                        input = text
                    },
                    onMenu = { scope.launch { drawerState.open() } },
                    onSend = { send(it) },
                    onMic = { onMicTap() }
                )
            }
        }
    }
}
