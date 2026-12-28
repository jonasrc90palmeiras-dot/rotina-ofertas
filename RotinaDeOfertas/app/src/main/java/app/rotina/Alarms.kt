package app.rotina

import android.app.*
import android.content.*
import android.net.Uri
import java.util.Calendar

object Alarms {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun intent(c: Context, action: String, id: String) =
        Intent(c, AlarmReceiver::class.java).setAction(action).setData(Uri.parse("rotina://$action/${Uri.encode(id)}"))

    private fun pi(c: Context, i: Intent) = PendingIntent.getBroadcast(c, 0, i, FLAGS)

    private fun set(c: Context, at: Long, i: Intent) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c, i))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c, i))
    }
    private fun cancel(c: Context, i: Intent) = c.getSystemService(AlarmManager::class.java).cancel(pi(c, i))

    fun next(time: String, days: Set<Int>): Long {
        val (h, m) = time.split(":").map { it.toInt() }
        for (d in 0..7) {
            val x = Calendar.getInstance()
            x.add(Calendar.DATE, d)
            x.set(Calendar.HOUR_OF_DAY, h); x.set(Calendar.MINUTE, m)
            x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0)
            if (x.timeInMillis > System.currentTimeMillis() && x.get(Calendar.DAY_OF_WEEK) in days) return x.timeInMillis
        }
        error("Rotina sem dias")
    }

    fun schedule(c: Context, r: Routine, time: String) {
        val at = next(time, r.days)
        set(c, at, intent(c, "start", "${r.id}~$time").putExtra("at", at))
    }

    fun remove(c: Context, r: Routine) {
        r.times.forEach { cancel(c, intent(c, "start", "${r.id}~$it")) }
        Store(c).pending.filter { it.key.startsWith("${r.id}~") }.forEach { finish(c, it.key, "Cancelada") }
        Store(c).routines = Store(c).routines.filter { it.id != r.id }
    }

    fun repeat(c: Context, key: String, minutes: Int) =
        set(c, System.currentTimeMillis() + minutes * 60_000L, intent(c, "repeat", key))

    fun finish(c: Context, key: String, status: String) {
        val s = Store(c)
        val p = s.pending.find { it.key == key } ?: return  // evita conclusão duplicada
        s.pending = s.pending - p
        s.history = listOf(Done(p.name, p.at, System.currentTimeMillis(), status)) + s.history
        cancel(c, intent(c, "repeat", key))
        c.getSystemService(NotificationManager::class.java).cancel(key, 0)
    }

    fun snooze(c: Context, key: String) {
        if (Store(c).pending.none { it.key == key }) return
        c.getSystemService(NotificationManager::class.java).cancel(key, 0)
        repeat(c, key, 10)
    }

    fun notify(c: Context, p: Pending) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("lembretes", "Lembretes", NotificationManager.IMPORTANCE_HIGH))
        fun action(a: String, label: String) =
            Notification.Action.Builder(null, label, pi(c, intent(c, a, p.key))).build()
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS)
        nm.notify(p.key, 0, Notification.Builder(c, "lembretes")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(p.name).setContentText("Hora de publicar as ofertas")
            .setContentIntent(open).setOngoing(true)
            .addAction(action("done", "CONCLUÍDO")).addAction(action("snooze", "ADIAR 10 MIN"))
            .build())
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.data?.lastPathSegment ?: return
        val s = Store(c)
        when (i.action) {
            "start" -> {
                val (rid, time) = id.split("~")
                val r = s.routines.find { it.id == rid } ?: return
                val at = i.getLongExtra("at", System.currentTimeMillis())
                val key = "$id~$at"
                if (s.pending.none { it.key == key }) {
                    val p = Pending(key, r.name, at)
                    s.pending = s.pending + p
                    Alarms.notify(c, p)
                    Alarms.repeat(c, key, r.interval)
                }
                Alarms.schedule(c, r, time)
            }
            "repeat" -> {
                val p = s.pending.find { it.key == id } ?: return
                val r = s.routines.find { id.startsWith("${it.id}~") } ?: return
                if (System.currentTimeMillis() - p.at > 86_400_000L) Alarms.finish(c, id, "Não concluída")
                else { Alarms.notify(c, p); Alarms.repeat(c, id, r.interval) }
            }
            "done" -> Alarms.finish(c, id, "Concluída")
            "snooze" -> Alarms.snooze(c, id)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val s = Store(c)
        s.routines.forEach { r -> r.times.forEach { Alarms.schedule(c, r, it) } }
        s.pending.forEach { Alarms.repeat(c, it.key, 1) }
    }
}
