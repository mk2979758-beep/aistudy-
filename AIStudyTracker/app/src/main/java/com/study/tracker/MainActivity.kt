package com.study.tracker

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

class Admin : DeviceAdminReceiver()

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    override fun onCreate(b: Bundle?) { super.onCreate(b); setContent { App() } }
    override fun onResume() { super.onResume(); refresh++ }

    private val dpm get() = getSystemService(DevicePolicyManager::class.java)
    private val admin get() = ComponentName(this, Admin::class.java)

    private fun allowed() = listOfNotNull(
        getSystemService(TelecomManager::class.java).defaultDialerPackage,
        Telephony.Sms.getDefaultSmsPackage(this), "com.google.android.gm", "com.whatsapp")

    private fun lock() {
        if (!dpm.isDeviceOwnerApp(packageName)) return
        dpm.setLockTaskPackages(admin, (allowed() + packageName + "com.android.server.telecom" + "com.android.phone").toTypedArray())
        dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD or
            DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO)
        startLockTask()
    }

    @Composable
    fun App() {
        val p = remember { prefs(this) }
        var tab by remember { mutableIntStateOf(0) }
        var theme by remember { mutableStateOf(p.getString("theme", "Nature")!!) }
        var alpha by remember { mutableFloatStateOf(p.getFloat("alpha", .16f)) }
        var corner by remember { mutableFloatStateOf(p.getFloat("corner", 24f)) }
        var hour by remember { mutableIntStateOf(LocalTime.now().hour) }
        LaunchedEffect(Unit) { while (true) { hour = LocalTime.now().hour; delay(60000) } }

        val sky = when {
            theme == "Dark" -> Color(0xFF05070A) to Color(0xFF102A2A)
            theme == "Light" -> Color(0xFFF7FAFC) to Color(0xFFD5F3EA)
            hour in 5..8 -> Color(0xFF6D4C7D) to Color(0xFFB5653B)
            hour in 9..16 -> Color(0xFF1D6FA5) to Color(0xFF2E7D55)
            hour in 17..19 -> Color(0xFF4A2C6D) to Color(0xFFA34A3A)
            else -> Color(0xFF050B24) to Color(0xFF14284B)
        }
        val top by animateColorAsState(sky.first, tween(3000), label = "top")
        val bottom by animateColorAsState(sky.second, tween(3000), label = "bottom")
        val light = theme == "Light"
        val text = if (light) Color(0xFF12201D) else Color.White

        val glass: @Composable (@Composable ColumnScope.() -> Unit) -> Unit = { body ->
            val shape = RoundedCornerShape(corner.dp)
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(shape)
                .background(Color.White.copy(alpha = if (light) .4f + alpha else alpha))
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.7f), Color.Cyan.copy(.15f))), shape)
                .padding(16.dp).animateContentSize(), content = body)
        }

        MaterialTheme(colorScheme = if (light) lightColorScheme(primary = Color(0xFF00796B)) else darkColorScheme(primary = Color(0xFF4DE1B0))) {
            CompositionLocalProvider(LocalContentColor provides text) {
                Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).safeDrawingPadding().padding(12.dp)) {
                    if (theme == "Nature" && (hour >= 20 || hour < 5)) Canvas(Modifier.fillMaxWidth().height(40.dp)) {
                        val r = Random(7)
                        repeat(40) { drawCircle(Color.White, 2f, Offset(r.nextFloat() * size.width, r.nextFloat() * size.height)) }
                        drawCircle(Color(0xFFEFF3D0), 30f, Offset(size.width - 50f, 40f))
                    }
                    Box(Modifier.weight(1f)) {
                        AnimatedContent(tab, label = "tab") { t ->
                            when (t) {
                                0 -> Home(glass)
                                1 -> Focus(glass)
                                2 -> Garden(glass)
                                else -> Column {
                                    glass {
                                        Text("Appearance", fontSize = 22.sp)
                                        Row { listOf("Dark", "Light", "Nature").forEach { n ->
                                            TextButton({ theme = n; p.edit().putString("theme", n).apply() }) { Text(if (n == theme) "● $n" else n) }
                                        } }
                                        Text("Glass opacity")
                                        Slider(alpha, { alpha = it; p.edit().putFloat("alpha", it).apply() }, valueRange = .05f..0.45f)
                                        Text("Corner radius")
                                        Slider(corner, { corner = it; p.edit().putFloat("corner", it).apply() }, valueRange = 4f..40f)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp)).background(Color.White.copy(.18f)).padding(6.dp)) {
                        listOf("⌂\nHome", "◎\nFocus", "♣\nGrow", "✦\nStyle").forEachIndexed { i, label ->
                            val bg by animateColorAsState(if (tab == i) Color(0x664DE1B0) else Color.Transparent, label = "nav")
                            Text(label, Modifier.weight(1f).clip(RoundedCornerShape(32.dp)).background(bg).clickable { tab = i }.padding(6.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun Home(glass: @Composable (@Composable ColumnScope.() -> Unit) -> Unit) {
        var apps by remember(refresh) { mutableStateOf(usage(this)) }
        var tasks by remember { mutableStateOf(loadTasks(this)) }
        var input by remember { mutableStateOf("") }
        var sleep by remember { mutableFloatStateOf(prefs(this).getFloat("sleep", 8f)) }
        var exam by remember { mutableStateOf(prefs(this).getString("exam", "2027-02-05")!!) }
        fun update(list: List<Task>) { tasks = list; saveTasks(this, list) }
        fun now() = LocalTime.now().let { it.hour * 60 + it.minute }
        fun clock(m: Int) = "%02d:%02d".format(m / 60 % 24, m % 60)
        fun dur(ms: Long) = "${ms / 3600000}h ${ms / 60000 % 60}m"
        LazyColumn {
            item { glass {
                Text("Exam countdown", fontSize = 20.sp)
                OutlinedTextField(exam, { exam = it; prefs(this@MainActivity).edit().putString("exam", it).apply() }, label = { Text("YYYY-MM-DD") })
                val left = runCatching { Duration.between(LocalDateTime.now(), LocalDate.parse(exam).atStartOfDay()) }.getOrNull()
                if (left != null) Text("${left.toDays()} days ${left.toHours() % 24} h ${left.toMinutes() % 60} min", fontSize = 22.sp)
            } }
            item { glass {
                Text("24-hour balance", fontSize = 20.sp)
                val screen = apps.sumOf { it.ms }
                val study = apps.filter { it.cat == "Study" }.sumOf { it.ms }
                CircularProgressIndicator(progress = { (screen / 86400000f).coerceIn(0f, 1f) })
                Text("Screen ${dur(screen)} • Study apps ${dur(study)}")
                Text("Sleep ${sleep.toInt()}h • Other waking time ${dur((86400000L - screen - sleep.toInt() * 3600000L).coerceAtLeast(0))}")
                Slider(sleep, { sleep = it; prefs(this@MainActivity).edit().putFloat("sleep", it).apply() }, valueRange = 4f..12f, steps = 7)
            } }
            item { glass {
                Text("Daily timetable", fontSize = 20.sp)
                OutlinedTextField(input, { input = it }, label = { Text("One per line: task, minutes") }, modifier = Modifier.fillMaxWidth())
                Row {
                    TextButton({
                        val new = input.lines().filter { it.isNotBlank() }.map {
                            Task(it.substringBeforeLast(",").trim(), 0, it.substringAfterLast(",").trim().toIntOrNull()?.coerceIn(5, 600) ?: 45, false)
                        }
                        if (new.isNotEmpty()) { update(schedule(tasks + new, tasks.firstOrNull()?.start ?: now())); input = "" }
                    }) { Text("Schedule") }
                    TextButton({ update(tasks.filter { it.done } + schedule(tasks.filter { !it.done }, now())) }) { Text("Recovery plan") }
                }
                tasks.forEachIndexed { i, t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(t.done, { d -> update(tasks.mapIndexed { j, x -> if (j == i) x.copy(done = d) else x }) })
                        Text("${clock(t.start)}–${clock(t.start + t.mins)}  ${t.title}", Modifier.weight(1f))
                        TextButton({ update(tasks.filterIndexed { j, _ -> j != i }) }) { Text("✕") }
                    }
                }
            } }
            item { glass {
                Text("App usage today", fontSize = 20.sp)
                Text("Tap an app to change its category")
                TextButton({ startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Grant Usage Access") }
            } }
            items(apps, key = { it.pkg }) { a -> glass {
                val total = apps.sumOf { it.ms }.coerceAtLeast(1)
                Column(Modifier.fillMaxWidth().clickable {
                    val next = categories[(categories.indexOf(a.cat) + 1) % categories.size]
                    prefs(this@MainActivity).edit().putString("cat:${a.pkg}", next).apply()
                    apps = apps.map { if (it.pkg == a.pkg) it.copy(cat = next) else it }
                }) {
                    Text(a.name)
                    Text("${dur(a.ms)} • ${a.ms * 100 / total}% • ${a.cat}", fontSize = 12.sp)
                }
            } }
        }
    }

    @Composable
    fun Focus(glass: @Composable (@Composable ColumnScope.() -> Unit) -> Unit) {
        var end by remember { mutableLongStateOf(prefs(this).getLong("end", 0)) }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var custom by remember { mutableFloatStateOf(45f) }
        var owner by remember(refresh) { mutableStateOf(dpm.isDeviceOwnerApp(packageName)) }
        LaunchedEffect(end) {
            if (end > System.currentTimeMillis()) lock()
            while (end > System.currentTimeMillis()) { now = System.currentTimeMillis(); delay(1000) }
            if (end > 0) { runCatching { stopLockTask() }; prefs(this@MainActivity).edit().remove("end").apply(); end = 0 }
        }
        fun start(min: Int) {
            end = System.currentTimeMillis() + min * 60000L
            prefs(this).edit().putLong("end", end).apply()
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            glass {
                Text("Ultra Focus", fontSize = 24.sp)
                if (!owner) Text("Blocking is OFF: set this app as Device Owner first (see README).")
                if (end > now) {
                    val s = (end - now) / 1000
                    Text("%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), fontSize = 52.sp)
                    allowed().forEach { pkg ->
                        packageManager.getLaunchIntentForPackage(pkg)?.let { intent ->
                            val name = packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                            Button({ startActivity(intent) }) { Text(name) }
                        }
                    }
                } else if (owner) {
                    listOf(30, 60, 120, 240).forEach { m -> Button({ start(m) }, Modifier.fillMaxWidth()) { Text("$m minutes") } }
                    Text("Custom: ${custom.toInt()} minutes")
                    Slider(custom, { custom = it }, valueRange = 5f..240f)
                    Button({ start(custom.toInt()) }) { Text("Start") }
                    TextButton({ @Suppress("DEPRECATION") dpm.clearDeviceOwnerApp(packageName); owner = false }) { Text("Remove Device Owner") }
                }
            }
        }
    }

    @Composable
    fun Garden(glass: @Composable (@Composable ColumnScope.() -> Unit) -> Unit) {
        val h = remember(refresh) { health(this, usage(this)) }
        val f = h / 100f
        val wind by rememberInfiniteTransition(label = "w").animateFloat(-6f, 6f,
            infiniteRepeatable(tween(2500), RepeatMode.Reverse), label = "wind")
        Column {
            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                val w = size.width
                val ground = size.height * .82f
                drawRect(lerp(Color(0xFF8D6E47), Color(0xFF3E8E41), f), Offset(0f, ground))
                drawOval(Color(0xFF4FB3D9), Offset(w * .6f, ground + 30f), androidx.compose.ui.geometry.Size(w * .35f * f, 50f * f))
                val trunk = Color(0xFF6D4C35)
                drawLine(trunk, Offset(w / 2, ground), Offset(w / 2, ground * .45f), 36f, StrokeCap.Round)
                listOf(-.25f to .3f, .25f to .28f, -.15f to .18f, .14f to .16f).forEach {
                    drawLine(trunk, Offset(w / 2, ground * .52f), Offset(w * (.5f + it.first), ground * it.second), 14f, StrokeCap.Round)
                }
                val r = Random(3)
                val leaf = lerp(Color(0xFFD4A017), Color(0xFF2FA84F), f)
                repeat((600 * f).toInt()) {
                    val x = w * (.18f + r.nextFloat() * .64f) + wind * r.nextFloat()
                    val y = ground * (.08f + r.nextFloat() * .42f)
                    drawOval(leaf.copy(alpha = .9f), Offset(x, y), androidx.compose.ui.geometry.Size(22f, 13f))
                }
                if (h > 60) repeat((h - 60) / 2) { drawCircle(Color(0xFFFF8AB3), 9f, Offset(r.nextFloat() * w, ground + r.nextFloat() * 25f)) }
            }
            glass {
                Text("Garden health $h%", fontSize = 22.sp)
                Text(if (h >= 75) "Healthy" else if (h >= 50) "Early stress" else if (h >= 25) "Drying" else "Severe drought")
                Text("Study and productive time heals it; social and entertainment time dries it.")
            }
        }
    }
}
