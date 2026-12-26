package com.purpledrops.honorenglish

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.util.Calendar

class MainActivity : ComponentActivity() {
    private val tick = mutableIntStateOf(0)
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> tick.intValue++; afterShizukuGrant() }

    /**
     * Shizuku only lists an app once the app has talked to it. As soon as Shizuku hands us its
     * connection, ask for permission once (first launch). The Shizuku screen has a button for later.
     */
    private val binderListener = Shizuku.OnBinderReceivedListener {
        tick.intValue++
        val prefs = Prefs(this)
        if (!Sh.granted() && !prefs.askedShizuku) {
            prefs.askedShizuku = true
            ShizukuLink.request()
        } else if (Sh.granted()) afterShizukuGrant()
    }

    private fun afterShizukuGrant() {
        if (!Sh.granted()) return
        Thread { Setup.grantAll(this); Setup.enableA11y(this); EnglishService.start(this, EnglishService.ACTION_RESCAN) }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        try {
            Shizuku.addRequestPermissionResultListener(permListener)
            Shizuku.addBinderReceivedListenerSticky(binderListener)
        } catch (_: Throwable) {}
        setContent { HeTheme { Root(tick) } }
    }

    override fun onResume() { super.onResume(); tick.intValue++ }

    override fun onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permListener)
            Shizuku.removeBinderReceivedListener(binderListener)
        } catch (_: Throwable) {}
        super.onDestroy()
    }
}

object ShizukuLink {
    enum class State { NOT_INSTALLED, NOT_RUNNING, TOO_OLD, NEEDS_OK, DENIED, READY }

    fun state(c: Context): State = when {
        !Setup.installed(c, Sh.SHIZUKU_PKG) -> State.NOT_INSTALLED
        !Sh.running() -> State.NOT_RUNNING
        (try { Shizuku.isPreV11() } catch (_: Throwable) { true }) -> State.TOO_OLD
        Sh.granted() -> State.READY
        (try { Shizuku.shouldShowRequestPermissionRationale() } catch (_: Throwable) { false }) -> State.DENIED
        else -> State.NEEDS_OK
    }

    /** Registers Englishify with Shizuku and shows Shizuku's Allow dialog. */
    fun request() { try { Shizuku.requestPermission(42) } catch (_: Throwable) {} }
}

// ---------- Theme: calm neutral base, one accent ----------
private val Accent = Color(0xFF3F4BC4)
private val AccentDark = Color(0xFFBAC1FF)
private val Good = Color(0xFF1B7A3A)
private val GoodDark = Color(0xFF7DD99A)
private val Warn = Color(0xFF8A5A00)
private val WarnDark = Color(0xFFF2C46B)

@Composable
fun HeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = AccentDark, onPrimary = Color(0xFF101560),
        background = Color(0xFF0B0B0E), surface = Color(0xFF0B0B0E),
        surfaceContainer = Color(0xFF17171C), surfaceContainerHigh = Color(0xFF1E1E24),
        onSurface = Color(0xFFEDEDF2), onSurfaceVariant = Color(0xFFB4B4BE)
    ) else lightColorScheme(
        primary = Accent, onPrimary = Color.White,
        background = Color(0xFFF6F6F9), surface = Color(0xFFF6F6F9),
        surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
        onSurface = Color(0xFF15161A), onSurfaceVariant = Color(0xFF4A4B55)
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable private fun goodColor() = if (isSystemInDarkTheme()) GoodDark else Good
@Composable private fun warnColor() = if (isSystemInDarkTheme()) WarnDark else Warn

@Composable
fun Root(tick: State<Int>) {
    var screen by remember { mutableStateOf("home") }
    BackHandler(enabled = screen != "home") { screen = "home" }
    when (screen) {
        "apps" -> AppsScreen { screen = "home" }
        "log" -> LogScreen { screen = "home" }
        "shizuku" -> ShizukuScreen(tick) { screen = "home" }
        else -> HomeScreen(tick, openApps = { screen = "apps" }, openLog = { screen = "log" }, openShizuku = { screen = "shizuku" })
    }
}

// ---------- Live status read from the phone ----------
data class Health(
    val shizuku: ShizukuLink.State, val screenOn: Boolean, val translatorReady: Boolean, val translatorBusy: Boolean,
    val voiceReady: Boolean, val notifOk: Boolean, val canSelfEnable: Boolean,
    val total: Int, val checked: Int, val counts: Map<String, Int>, val lastLog: LogStore.Entry?
) { val fullPower get() = shizuku == ShizukuLink.State.READY }

private fun readHealth(c: Context): Health {
    val st = Store.all(c)
    val total = try { c.packageManager.getInstalledApplications(0).size - 1 } catch (_: Exception) { 0 }
    return Health(
        ShizukuLink.state(c), Setup.a11yOn(c), Tr.ready, Tr.downloading,
        Setup.installed(c, Setup.GOOGLE_TTS),
        Build.VERSION.SDK_INT < 33 || Setup.has(c, Manifest.permission.POST_NOTIFICATIONS),
        Setup.has(c, Manifest.permission.WRITE_SECURE_SETTINGS) || Sh.granted(),
        total, st.size, st.values.groupingBy { it.step.group }.eachCount(),
        LogStore.read(c, 1).firstOrNull()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(tick: State<Int>, openApps: () -> Unit, openLog: () -> Unit, openShizuku: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { Prefs(c) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var h by remember { mutableStateOf(readHealth(c)) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(tick.value) {
        while (true) { h = withContext(Dispatchers.IO) { readHealth(c) }; delay(1500) }
    }

    fun makeEnglish() {
        busy = true
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                if (Sh.ready()) Setup.grantAll(c)
                val screen = Setup.enableA11y(c)
                Setup.ttsEnglish(c)
                if (!Tr.ready) Tr.download { _, _ -> }
                EnglishService.start(c, EnglishService.ACTION_ALL)
                if (Sh.ready() || Setup.has(c, "android.permission.CHANGE_CONFIGURATION")) {
                    val m = Setup.systemEnglish(c)
                    LogStore.add(c, "android", LogStore.SYSTEM, m)
                    m + " Apps are being switched in the background."
                } else if (screen) "Screen translation is on. Add Shizuku power to switch apps to English for real."
                else "Turn on screen translation first (step above)."
            }
            busy = false
            snack.showSnackbar(msg)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Englishify", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = { makeEnglish() }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(12.dp)); Text("Switching to English…")
                    } else Text("Make everything English", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = pad.calculateTopPadding() + 4.dp, bottom = pad.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { StatusCard(h, openShizuku) }
            if (!h.screenOn || !h.translatorReady || !h.notifOk) item { SetupCard(h) { scope.launch { h = withContext(Dispatchers.IO) { readHealth(c) } } } }
            if (h.checked > 0) item { ProgressCard(h, openApps) }
            item { ActivityCard(h.lastLog, openLog) }
            item { OptionsCard(prefs, h, openShizuku) }
            item {
                Text(
                    "Made by Purpledrops from heaven",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CardBox(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), content = content)
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Pill(text: String, good: Boolean) {
    val col = if (good) goodColor() else warnColor()
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(col.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (good) Icons.Filled.CheckCircle else Icons.Filled.Info, contentDescription = null, tint = col, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun StatusCard(h: Health, openShizuku: () -> Unit) {
    val ready = h.screenOn && h.translatorReady
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ready) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null,
                tint = if (ready) goodColor() else warnColor(), modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (ready) "On and working" else "A few steps left", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Pill(if (h.fullPower) "Full power" else "Screen mode", h.fullPower || ready)
            }
        }
        if (!h.fullPower) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = openShizuku, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add Shizuku power") }
        }
    }
}

@Composable
private fun SetupCard(h: Health, onChanged: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    CardBox {
        CardTitle("Get set up")
        Spacer(Modifier.height(4.dp))
        if (!h.screenOn) SetupRow(
            "Turn on screen translation",
            if (h.canSelfEnable) null
            else "If the switch is greyed out: App info > ⋮ > Allow restricted settings.",
            "Turn on"
        ) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { if (Sh.ready()) Setup.grantAll(c); Setup.enableA11y(c) }
                if (!ok) c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                onChanged()
            }
        } else DoneRow("Screen translation is on")
        if (!h.translatorReady) SetupRow(
            "Download translator",
            if (h.translatorBusy) "Downloading…" else "About 30 MB, once.",
            if (h.translatorBusy) null else "Download"
        ) {
            Tr.download { ok, _ ->
                Toast.makeText(c, if (ok) "Translator ready" else "Download didn't finish. Check the internet and try again.", Toast.LENGTH_LONG).show()
                onChanged()
            }
        } else DoneRow("Offline translator ready")
        if (!h.notifOk && Build.VERSION.SDK_INT >= 33) SetupRow("Allow quiet notification", "Needed to keep Englishify running.", "Allow") {
            scope.launch {
                withContext(Dispatchers.IO) { Sh.run("pm grant " + c.packageName + " android.permission.POST_NOTIFICATIONS") }
                if (!Sh.ready()) c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
                onChanged()
            }
        }
    }
}

@Composable
private fun SetupRow(title: String, body: String?, action: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(warnColor()))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(action) }
        }
    }
}

@Composable
private fun DoneRow(title: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = goodColor(), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProgressCard(h: Health, openApps: () -> Unit) {
    val done = h.counts["done"] ?: 0
    val computer = h.counts["computer"] ?: 0
    val screen = h.counts["screen"] ?: 0
    CardBox {
        Row(Modifier.fillMaxWidth().clickable(onClick = openApps).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle("Your apps")
                Text(
                    if (h.checked < h.total) h.checked.toString() + " of " + h.total + " checked"
                    else "All " + h.total + " checked",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "See every app")
        }
        if (h.checked < h.total) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { if (h.total == 0) 0f else h.checked / h.total.toFloat() },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Stat("English", done, Modifier.weight(1f))
            Stat("Covered", screen, Modifier.weight(1f))
            Stat("Computer", computer, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, n: Int, m: Modifier) {
    Column(
        m.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Text(n.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun ActivityCard(last: LogStore.Entry?, openLog: () -> Unit) {
    val c = LocalContext.current
    CardBox {
        Row(Modifier.fillMaxWidth().clickable(onClick = openLog).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle("Activity")
                Text(
                    if (last == null) "No activity yet"
                    else LogStore.title(last.action) + " · " + last.app + " · " + timeText(c, last.ts),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open activity")
        }
    }
}

@Composable
private fun OptionsCard(prefs: Prefs, h: Health, openShizuku: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(prefs.autoEnglish) }
    var live by remember { mutableStateOf(prefs.liveLayer) }
    var ocr by remember { mutableStateOf(prefs.imageOcr) }
    var speak by remember { mutableStateOf(prefs.speakAssistant) }
    var quiet by remember { mutableStateOf(prefs.quietAssistant) }
    var speakAll by remember { mutableStateOf(prefs.speakAll) }
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    CardBox {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Options", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = if (open) "Hide options" else "Show options")
        }
        AnimatedVisibility(open) {
            Column {
                ToggleRow("Switch apps to English", auto, enabled = h.fullPower) {
                    auto = it; prefs.autoEnglish = it; if (it) EnglishService.start(c, EnglishService.ACTION_RESCAN)
                }
                ToggleRow("Cover leftover Chinese", live) {
                    live = it; prefs.liveLayer = it; LiveTranslateService.instance?.refresh()
                }
                AnimatedVisibility(live) {
                    ToggleRow("Pictures and videos", ocr) {
                        ocr = it; prefs.imageOcr = it; LiveTranslateService.instance?.refresh()
                    }
                }
                ToggleRow("Read YOYO aloud", speak) { speak = it; prefs.speakAssistant = it }
                AnimatedVisibility(speak) {
                    ToggleRow("Mute YOYO meanwhile", quiet) { quiet = it; prefs.quietAssistant = it }
                }
                ToggleRow("Read all new English", speakAll) { speakAll = it; prefs.speakAll = it }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = openShizuku, modifier = Modifier.heightIn(min = 48.dp)) { Text("Shizuku power") }
                TextButton(onClick = {
                    try { c.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) {
                        Toast.makeText(c, "Voice settings aren't available on this phone.", Toast.LENGTH_LONG).show()
                    }
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Voice settings") }
                if (!h.voiceReady) TextButton(onClick = {
                    try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Setup.GOOGLE_TTS))) }
                    catch (_: Exception) { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + Setup.GOOGLE_TTS))) }
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Get an English voice") }
                TextButton(onClick = { EnglishService.start(c, EnglishService.ACTION_ALL) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Check all apps again") }
                if (h.fullPower) TextButton(onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) {
                            c.packageManager.getInstalledApplications(0).count { Setup.resetAppLanguage(it.packageName).ok }
                        }
                        Toast.makeText(c, if (n > 0) "Apps now follow the phone language again." else "Couldn't undo. Is Shizuku running?", Toast.LENGTH_LONG).show()
                    }
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo app language changes", color = MaterialTheme.colorScheme.error) }
                Text(
                    "Version " + versionName(c) + " · translations stay on this phone",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 6.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked && enabled, enabled = enabled, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = title })
    }
}

private fun versionName(c: Context) = try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }

// ---------- Shizuku power ----------
private typealias S = ShizukuLink.State
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShizukuScreen(tick: State<Int>, onBack: () -> Unit) {
    val c = LocalContext.current
    var st by remember { mutableStateOf(ShizukuLink.state(c)) }
    LaunchedEffect(tick.value) { while (true) { st = ShizukuLink.state(c); delay(1000) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Shizuku power") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                val (label, action) = when (st) {
                    S.NOT_INSTALLED -> "Get Shizuku" to { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }
                    S.NOT_RUNNING, S.TOO_OLD -> "Open Shizuku" to { c.packageManager.getLaunchIntentForPackage(Sh.SHIZUKU_PKG)?.let { c.startActivity(it) }; Unit }
                    S.DENIED -> "Open Shizuku to allow" to { c.packageManager.getLaunchIntentForPackage(Sh.SHIZUKU_PKG)?.let { c.startActivity(it) }; Unit }
                    S.NEEDS_OK -> "Enable Shizuku power" to { ShizukuLink.request() }
                    S.READY -> "Done" to onBack
                }
                Button(
                    onClick = action,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) { Text(label, style = MaterialTheme.typography.titleMedium) }
            }
        }
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = pad.calculateTopPadding() + 4.dp, bottom = pad.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CardBox {
                    Pill(if (st == S.READY) "Connected" else "Not connected", st == S.READY)
                    Spacer(Modifier.height(12.dp))
                    Text("Optional extra power", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Switches apps to their real English text.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                CardBox {
                    CardTitle("Steps")
                    Spacer(Modifier.height(4.dp))
                    StepRow(1, "Install Shizuku", st != S.NOT_INSTALLED, "Free from shizuku.rikka.app.")
                    StepRow(2, "Start Shizuku", st !in setOf(S.NOT_INSTALLED, S.NOT_RUNNING, S.TOO_OLD),
                        if (st == S.TOO_OLD) "Update Shizuku, then start it." else "Start via Wireless debugging. Needed after each restart.")
                    StepRow(3, "Allow Englishify", st == S.READY, when (st) {
                        S.DENIED -> "Open Shizuku and allow Englishify."
                        else -> "Tap Enable, then Allow all the time."
                    })
                }
            }
        }
    }
}

@Composable
private fun StepRow(n: Int, title: String, done: Boolean, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (done) goodColor() else MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            if (done) Icon(Icons.Filled.CheckCircle, contentDescription = "Done", tint = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.size(18.dp))
            else Text(n.toString(), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Activity log ----------
private fun timeText(c: Context, ts: Long) = DateFormat.getTimeFormat(c).format(java.util.Date(ts))

private fun dayText(ts: Long): String {
    val now = Calendar.getInstance(); val d = Calendar.getInstance().apply { timeInMillis = ts }
    val sameYear = now.get(Calendar.YEAR) == d.get(Calendar.YEAR)
    val diff = now.get(Calendar.DAY_OF_YEAR) - d.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && diff == 0 -> "Today"
        sameYear && diff == 1 -> "Yesterday"
        else -> DateFormat.format("EEE d MMM yyyy", d).toString()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var entries by remember { mutableStateOf<List<LogStore.Entry>?>(null) }
    var filter by remember { mutableStateOf("All") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { entries = withContext(Dispatchers.IO) { LogStore.read(c) } }
    val filters = listOf("All", "Changes", "On screen", "Problems")
    val shown = entries?.filter {
        when (filter) {
            "Changes" -> it.action in setOf(LogStore.LOCALE, LogStore.OVERLAY, LogStore.REBUILT, LogStore.SYSTEM)
            "On screen" -> it.action in setOf(LogStore.SCREEN, LogStore.IMAGE)
            "Problems" -> it.action == LogStore.LOCALE_FAIL
            else -> true
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Activity") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                actions = {
                    if (!entries.isNullOrEmpty()) IconButton(onClick = {
                        scope.launch {
                            val backup = withContext(Dispatchers.IO) { LogStore.rawLines(c).also { LogStore.clear(c) } }
                            reload++
                            val r = snack.showSnackbar("Activity cleared", actionLabel = "Undo", duration = SnackbarDuration.Long)
                            if (r == SnackbarResult.ActionPerformed) { withContext(Dispatchers.IO) { LogStore.restore(c, backup) }; reload++ }
                        }
                    }) { Icon(Icons.Filled.Delete, contentDescription = "Clear activity") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { SnackbarHost(snack) }
    ) { pad ->
        if (shown == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Loading…") }
            }
            return@Scaffold
        }
        LazyColumn(contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp)) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
                }
            }
            if (shown.isEmpty()) item {
                Text(
                    if (entries!!.isEmpty()) "Nothing yet." else "Nothing in this group yet.",
                    modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            var lastDay = ""
            shown.forEach { e ->
                val day = dayText(e.ts)
                if (day != lastDay) {
                    lastDay = day
                    item {
                        Text(day, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() })
                    }
                }
                item { LogRow(e) }
            }
        }
    }
}

@Composable
private fun LogRow(e: LogStore.Entry) {
    val c = LocalContext.current
    val problem = e.action == LogStore.LOCALE_FAIL
    val change = e.action in setOf(LogStore.LOCALE, LogStore.OVERLAY, LogStore.REBUILT, LogStore.SYSTEM)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Icon(
            when { problem -> Icons.Filled.Warning; change -> Icons.Filled.CheckCircle; else -> Icons.Filled.Info },
            contentDescription = null,
            tint = when { problem -> warnColor(); change -> goodColor(); else -> MaterialTheme.colorScheme.primary },
            modifier = Modifier.size(22.dp).padding(top = 2.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.app, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(timeText(c, e.ts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(LogStore.title(e.action), style = MaterialTheme.typography.bodyMedium)
            if (e.detail.isNotBlank()) Text(e.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Every app ----------
data class AppItem(val pkg: String, val label: String, val system: Boolean, val status: AppStatus?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(onBack: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { Prefs(c) }
    var rows by remember { mutableStateOf<List<AppItem>?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    LaunchedEffect(Unit) {
        rows = withContext(Dispatchers.IO) {
            val pm = c.packageManager
            val st = Store.all(c)
            pm.getInstalledApplications(0).filter { it.packageName != c.packageName }.map {
                AppItem(it.packageName, it.loadLabel(pm).toString(), it.flags and ApplicationInfo.FLAG_SYSTEM != 0, st[it.packageName])
            }.sortedBy { it.label.lowercase() }
        }
    }
    val filters = listOf("All", "Needs help", "Installed by me", "System")
    val shown = rows?.filter { r ->
        (query.isBlank() || r.label.contains(query, true) || r.pkg.contains(query, true)) && when (filter) {
            "Needs help" -> r.status?.step?.group != "done"
            "Installed by me" -> !r.system
            "System" -> r.system
            else -> true
        }
    }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                TextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp)
                )
            },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )
    }) { pad ->
        when {
            shown == null -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Loading…") }
            }
            else -> LazyColumn(contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp)) {
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
                    }
                }
                if (shown.isEmpty()) item {
                    Text(if (query.isNotBlank()) "No apps match \"" + query + "\"." else "Nothing here.",
                        modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(shown, key = { it.pkg }) { r -> AppRow(r, prefs) }
            }
        }
    }
}

@Composable
private fun AppRow(r: AppItem, prefs: Prefs) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(!prefs.isExcluded(r.pkg)) }
    val icon by produceState<ImageBitmap?>(null, r.pkg) {
        value = withContext(Dispatchers.IO) { try { c.packageManager.getApplicationIcon(r.pkg).toBitmap(96, 96).asImageBitmap() } catch (_: Exception) { null } }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) { icon?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.status?.step?.label ?: "Waiting to be checked", style = MaterialTheme.typography.bodyMedium,
                color = when (r.status?.step?.group) { "done" -> goodColor(); "computer" -> warnColor(); else -> MaterialTheme.colorScheme.onSurfaceVariant })
        }
        Switch(checked = on, modifier = Modifier.semantics { contentDescription = "Use English in " + r.label }, onCheckedChange = { v ->
            on = v; prefs.setExcluded(r.pkg, !v)
            scope.launch {
                val res = withContext(Dispatchers.IO) { if (v) Setup.setAppEnglish(r.pkg) else Setup.resetAppLanguage(r.pkg) }
                if (res.ok) withContext(Dispatchers.IO) { LogStore.add(c, r.pkg, if (v) LogStore.LOCALE else LogStore.CHECKED, if (v) "Turned on by you" else "Back to the phone language (by you)") }
                else Toast.makeText(c, "Couldn't change " + r.label + ". " + (if (!Sh.ready()) "This needs Shizuku power." else "This app doesn't allow it."), Toast.LENGTH_LONG).show()
            }
        })
    }
}
