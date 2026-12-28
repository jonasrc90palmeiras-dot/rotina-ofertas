package app.rotina

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.*

fun fmt(t: Long): String = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date(t))

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else if (dark) darkColorScheme() else lightColorScheme()
            MaterialTheme(colors) { App() }
        }
    }
}

@Composable
fun Item(title: String, sub: String, buttons: @Composable RowScope.() -> Unit = {}) =
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons)
        }
    }

@Composable
fun App() {
    val c = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Routine?>(null) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); tick++ } }
    val s = Store(c)
    Scaffold(bottomBar = {
        NavigationBar {
            listOf("Agenda" to Icons.Default.DateRange, "Rotinas" to Icons.Default.List,
                "Histórico" to Icons.Default.CheckCircle).forEachIndexed { i, (label, icon) ->
                NavigationBarItem(tab == i, { tab = i; editing = null }, { Icon(icon, null) }, label = { Text(label) })
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val now = tick
            val edit = editing
            if (edit != null) Editor(edit) { editing = null }
            else if (tab == 0) run {
                val am = c.getSystemService(android.app.AlarmManager::class.java)
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) Button({
                    c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}")))
                }) { Text("Permitir alarmes exatos") }
                if (!c.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) Button({
                    c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
                }) { Text("Ativar notificações") }
                Text("Pendentes", style = MaterialTheme.typography.headlineSmall)
                s.pending.forEach { p ->
                    Item(p.name, "Programada: ${fmt(p.at)}") {
                        Button({ Alarms.finish(c, p.key, "Concluída"); tick++ }) { Text("Concluído") }
                        OutlinedButton({ Alarms.snooze(c, p.key) }) { Text("Adiar 10 min") }
                    }
                }
                Text("Próximos lembretes", style = MaterialTheme.typography.headlineSmall)
                s.routines.flatMap { r -> r.times.map { Alarms.next(it, r.days) to r } }.sortedBy { it.first }
                    .forEach { (at, r) -> Item(r.name, "${fmt(at)} · ${r.platform}") }
            } else if (tab == 1) run {
                Button({ editing = Routine(UUID.randomUUID().toString(), "", "", listOf("09:00"), (1..7).toSet(), 20) },
                    Modifier.fillMaxWidth()) { Text("Nova rotina") }
                s.routines.forEach { r ->
                    Item(r.name, "${r.platform} · ${r.times.joinToString()} · repete a cada ${r.interval} min") {
                        TextButton({ editing = r }) { Text("Editar") }
                        TextButton({ Alarms.remove(c, r); tick++ }) { Text("Excluir") }
                    }
                }
            } else run {
                s.history.forEach { Item(it.name, "${it.status}\nProgramada: ${fmt(it.at)}\nRegistro: ${fmt(it.doneAt)}") }
            }
        }
    }
}

@Composable
fun Editor(r: Routine, close: () -> Unit) {
    val c = LocalContext.current
    var name by remember { mutableStateOf(r.name) }
    var platform by remember { mutableStateOf(r.platform) }
    var times by remember { mutableStateOf(r.times.joinToString(", ")) }
    var interval by remember { mutableStateOf(r.interval.toString()) }
    var days by remember { mutableStateOf(r.days) }
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nome") })
    OutlinedTextField(platform, { platform = it }, Modifier.fillMaxWidth(), label = { Text("Plataforma ou categoria") })
    OutlinedTextField(times, { times = it }, Modifier.fillMaxWidth(), label = { Text("Horários (09:00, 14:30)") })
    OutlinedTextField(interval, { interval = it }, Modifier.fillMaxWidth(), label = { Text("Repetir a cada (min, mínimo 10)") })
    listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb").chunked(4).forEachIndexed { row, names ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, n ->
                val d = row * 4 + i + 1
                FilterChip(d in days, { days = if (d in days) days - d else days + d }, { Text(n) })
            }
        }
    }
    val list = times.split(",").map { it.trim() }.distinct()
    val min = interval.toIntOrNull() ?: 0
    val ok = name.isNotBlank() && days.isNotEmpty() && min >= 10 &&
        list.all { Regex("([01]\\d|2[0-3]):[0-5]\\d").matches(it) }
    Button({
        val s = Store(c)
        s.routines.find { it.id == r.id }?.let { Alarms.remove(c, it) }
        val new = Routine(r.id, name.trim(), platform.trim(), list, days, min)
        s.routines = s.routines + new
        list.forEach { Alarms.schedule(c, new, it) }
        close()
    }, Modifier.fillMaxWidth(), enabled = ok) { Text("Salvar") }
    TextButton(close) { Text("Cancelar") }
}
