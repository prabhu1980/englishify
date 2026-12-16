package com.purpledrops.honorenglish

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private val tick = mutableIntStateOf(0)
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> tick.intValue++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        try { Shizuku.addRequestPermissionResultListener(permListener) } catch (_: Throwable) {}
        setContent { HeTheme { Root(tick) } }
    }

    override fun onResume() { super.onResume(); tick.intValue++ }

    override fun onDestroy() {
        try { Shizuku.removeRequestPermissionResultListener(permListener) } catch (_: Throwable) {}
        super.onDestroy()
    }
}

// ---------- Theme: calm neutral base, one accent ----------
private val Accent = Color(0xFF3F4BC4)       // 7.3:1 on white
private val AccentDark = Color(0xFFBAC1FF)   // 10:1 on near-black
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

@Composable
private fun goodColor() = if (isSystemInDarkTheme()) GoodDark else Good
@Composable
private fun warnColor() = if (isSystemInDarkTheme()) WarnDark else Warn

@Composable
fun Root(tick: State<Int>) {
    var screen by remember { mutableStateOf("home") }
    BackHandler(enabled = screen != "home") { screen = "home" }
    if (screen == "home") HomeScreen(tick) { screen = "apps" } else AppsScreen { screen = "home" }
}

// ---------- Live status read from the phone ----------
data class Health(
    val shizukuInstalled: Boolean, val shizukuRunning: Boolean, val shizukuOk: Boolean,
    val screenOn: Boolean, val translatorReady: Boolean, val translatorBusy: Boolean,
    val voiceReady: Boolean, val notifOk: Boolean,
    val total: Int, val checked: Int, val counts: Map<String, Int>
)

private fun readHealth(c: Context): Health {
    val st = Store.all(c)
    val total = try { c.packageManager.getInstalledApplications(0).size - 1 } catch (_: Exception) { 0 }
    return Health(
        Setup.installed(c, Sh.SHIZUKU_PKG), Sh.running(), Sh.granted(),
        Setup.a11yOn(c), Tr.ready, Tr.downloading,
        Setup.installed(c, Setup.GOOGLE_TTS),
        Build.VERSION.SDK_INT < 33 || Setup.has(c, Manifest.permission.POST_NOTIFICATIONS),
        total, st.size, st.values.groupingBy { it.step.group }.eachCount()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(tick: State<Int>, openApps: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { Prefs(c) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var h by remember { mutableStateOf(readHealth(c)) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(tick.value) {
        while (true) { h = withContext(Dispatchers.IO) { readHealth(c) }; delay(1500) }
    }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    fun makeEnglish() {
        busy = true
        scope.launch {
            val msg = withContext(Dispatchers.IO) {
                if (Sh.ready()) Setup.grantAll(c)
                Setup.enableA11y(c)
                Setup.ttsEnglish(c)
                if (!Tr.ready) Tr.download { _, _ -> }
                EnglishService.start(c, EnglishService.ACTION_ALL)
                Setup.systemEnglish(c)
            }
            busy = false
            snack.showSnackbar(msg + " Apps are being switched in the background.")
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("English Layer", fontWeight = FontWeight.SemiBold) },
                scrollBehavior = bar,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = { makeEnglish() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 56.dp),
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = pad.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { StatusCard(h) }
            val needsSetup = !h.shizukuOk || !h.screenOn || !h.translatorReady || !h.notifOk
            if (needsSetup) item { SetupCard(h, onChanged = { scope.launch { h = withContext(Dispatchers.IO) { readHealth(c) } } }) }
            if (h.checked > 0) item { ProgressCard(h, openApps) }
            item { BehaviourCard(prefs, h) }
            item { MoreCard(h) }
        }
    }
}

@Composable
private fun CardBox(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
private fun StatusCard(h: Health) {
    val ready = h.screenOn && h.translatorReady
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ready) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null,
                tint = if (ready) goodColor() else warnColor(), modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Text(if (ready) "On and working" else "A few steps left", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (ready) "Apps are switched to English where they can be. Any Chinese left on screen is covered with English, made on your phone."
            else "Finish the steps below, then tap Make everything English.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SetupCard(h: Health, onChanged: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    CardBox {
        Text("Get set up", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        when {
            !h.shizukuInstalled -> SetupRow("Install Shizuku", "A free helper app that lets English Layer change language settings without rooting.", "Get Shizuku") {
                c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            }
            !h.shizukuRunning -> SetupRow("Start Shizuku", "Open Shizuku and start it with Wireless debugging, then come back here.", "Open Shizuku") {
                c.packageManager.getLaunchIntentForPackage(Sh.SHIZUKU_PKG)?.let { c.startActivity(it) }
            }
            !h.shizukuOk -> SetupRow("Allow English Layer in Shizuku", "Shizuku will ask once. Tap Allow all the time.", "Allow") {
                try { Shizuku.requestPermission(1) } catch (_: Throwable) {}
            }
            else -> DoneRow("Shizuku connected")
        }
        if (!h.screenOn) SetupRow("Turn on screen translation", "Covers any Chinese still showing with English.", "Turn on") {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { if (Sh.ready()) Setup.grantAll(c); Setup.enableA11y(c) }
                if (!ok) {
                    c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    Toast.makeText(c, "Find English Layer under Downloaded apps and turn it on.", Toast.LENGTH_LONG).show()
                }
                onChanged()
            }
        } else DoneRow("Screen translation is on")
        if (!h.translatorReady) SetupRow(
            "Download the offline translator",
            if (h.translatorBusy) "Downloading about 30 MB. You can leave this screen." else "About 30 MB, once. After that, translation works without internet.",
            if (h.translatorBusy) null else "Download"
        ) {
            Tr.download { ok, err ->
                Toast.makeText(c, if (ok) "Translator ready" else "Download didn't finish. Check the internet and try again.", Toast.LENGTH_LONG).show()
                onChanged()
            }
        } else DoneRow("Offline translator ready")
        if (!h.notifOk && Build.VERSION.SDK_INT >= 33) SetupRow("Allow a quiet notification", "Android needs one small notification to keep English Layer running.", "Allow") {
            scope.launch { withContext(Dispatchers.IO) { Sh.run("pm grant " + c.packageName + " android.permission.POST_NOTIFICATIONS") }; onChanged() }
        }
    }
}

@Composable
private fun SetupRow(title: String, body: String, action: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(warnColor()))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Row(Modifier.fillMaxWidth().clickable(onClick = openApps).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your apps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (h.checked < h.total) "Checked " + h.checked + " of " + h.total + ". This runs slowly in the background."
                    else "All " + h.total + " apps checked.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "See every app")
        }
        if (h.checked < h.total) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(progress = { if (h.total == 0) 0f else h.checked / h.total.toFloat() }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Stat("In English", done, Modifier.weight(1f))
            Stat("Covered on screen", screen, Modifier.weight(1f))
            Stat("Fixable on a computer", computer, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, n: Int, m: Modifier) {
    Column(m.clip(RoundedCornerShape(14.dp)).then(Modifier.background(MaterialTheme.colorScheme.background)).padding(12.dp)) {
        Text(n.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
private fun BehaviourCard(prefs: Prefs, h: Health) {
    var auto by remember { mutableStateOf(prefs.autoEnglish) }
    var live by remember { mutableStateOf(prefs.liveLayer) }
    var speak by remember { mutableStateOf(prefs.speakAssistant) }
    var quiet by remember { mutableStateOf(prefs.quietAssistant) }
    var speakAll by remember { mutableStateOf(prefs.speakAll) }
    val c = LocalContext.current
    CardBox {
        Text("What English Layer does", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        ToggleRow("Switch apps to English", "Asks every app, including new ones, to use its English text.", auto) {
            auto = it; prefs.autoEnglish = it; if (it) EnglishService.start(c, EnglishService.ACTION_RESCAN)
        }
        ToggleRow("Cover leftover Chinese", "Places English over any Chinese still on screen, in every app and menu.", live) {
            live = it; prefs.liveLayer = it; LiveTranslateService.instance?.refresh()
        }
        ToggleRow("Read YOYO's answers aloud", if (h.voiceReady) "Speaks the assistant's replies in English." else "Needs an English voice. Install Speech Services by Google.", speak) {
            speak = it; prefs.speakAssistant = it
        }
        AnimatedVisibility(speak) {
            ToggleRow("Mute YOYO's own voice meanwhile", "Mutes media sound while the English reply is read.", quiet) { quiet = it; prefs.quietAssistant = it }
        }
        ToggleRow("Read all new English aloud", "For any app. Can be chatty.", speakAll) { speakAll = it; prefs.speakAll = it }
    }
}

@Composable
private fun ToggleRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 10.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun MoreCard(h: Health) {
    var open by remember { mutableStateOf(false) }
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    CardBox {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("More options", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = if (open) "Hide" else "Show")
        }
        AnimatedVisibility(open) {
            Column {
                TextButton(onClick = {
                    try { c.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) {
                        Toast.makeText(c, "Voice settings aren't available on this phone.", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Open voice settings") }
                if (!h.voiceReady) TextButton(onClick = {
                    try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Setup.GOOGLE_TTS))) }
                    catch (_: Exception) { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + Setup.GOOGLE_TTS))) }
                }) { Text("Get an English voice") }
                TextButton(onClick = { EnglishService.start(c, EnglishService.ACTION_ALL) }) { Text("Check all apps again") }
                TextButton(onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) {
                            c.packageManager.getInstalledApplications(0).count { Setup.resetAppLanguage(it.packageName).ok }
                        }
                        Toast.makeText(c, if (n > 0) "Apps now follow the phone language again." else "Couldn't undo. Is Shizuku running?", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Undo app language changes", color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Files for the computer step are saved in Android/data/" + c.packageName + "/files/export. " +
                        "Translations stay on this phone. Saved translations: " + Tr.cacheSize() + ".",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Loading your apps…")
                }
            }
            else -> LazyColumn(contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 16.dp)) {
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filters) { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) }) }
                    }
                }
                if (shown.isEmpty()) item {
                    Text(if (query.isNotBlank()) "No apps match \"" + query + "\"." else "Nothing here. Every app in this group is already in English.",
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
    val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, r.pkg) {
        value = withContext(Dispatchers.IO) { try { c.packageManager.getApplicationIcon(r.pkg).toBitmap(96, 96).asImageBitmap() } catch (_: Exception) { null } }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                if (!res.ok) {
                    Toast.makeText(c, "Couldn't change " + r.label + ". " + (if (!Sh.ready()) "Shizuku isn't connected." else "This app doesn't allow it."), Toast.LENGTH_LONG).show()
                }
            }
        })
    }
}
