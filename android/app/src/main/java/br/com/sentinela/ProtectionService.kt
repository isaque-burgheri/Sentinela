package br.com.sentinela

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.*
import java.util.concurrent.TimeUnit

class ProtectionService: Service() {
    private var ble: BleLink? = null
    private var job: java.util.concurrent.ScheduledExecutorService? = null
    private var networkJob: java.util.concurrent.ScheduledExecutorService? = null
    private var lastSync=0L
    private var lastLocation=0L
    private val tickPending=java.util.concurrent.atomic.AtomicBoolean(false)
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        channels(this)
        try {
            val useBle=Repository.get(this).vault.config("bleEnabled","false")=="true"
            if(useBle) check(checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED) { "Autorize Bluetooth antes de iniciar" }
            var types=ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            if(useBle) types=types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED) types=types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            startForeground(1,notification(this,"Proteção ativa • toque para abrir"),types)
            active=true
            if(useBle) ble=BleLink(this)
            val sync=RemoteSync(this)
            job=java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
            networkJob=java.util.concurrent.Executors.newSingleThreadScheduledExecutor()
            networkJob!!.scheduleWithFixedDelay({ if(active) sync.sync() },0,15,TimeUnit.SECONDS)
            job!!.scheduleWithFixedDelay({
                if(tickPending.compareAndSet(false,true)) Engine.worker.execute {
                try {
                    val repo=Repository.get(this)
                    ble?.tick(); Engine.get(this).tick()
                    val now=System.currentTimeMillis()
                    val state=repo.dao.state()?.state
                    if(state in setOf("ROUBADO","SOS","VINGANCA") && now-lastLocation>=repo.vault.config("locationSeconds","60").toLong().coerceIn(30,3600)*1000) { lastLocation=now; runCatching { Effects(this).locate() } }
                } catch(e: Exception) { Repository.get(this).log("service_error",e.javaClass.simpleName) } finally { tickPending.set(false) }
                }
            },0,2,TimeUnit.SECONDS)
        } catch(e: Exception) { Engine.worker.execute { Repository.get(this).log("service_blocked",e.javaClass.simpleName) }; stopSelf() }
    }
    override fun onStartCommand(intent: Intent?,flags: Int,startId: Int): Int = START_NOT_STICKY
    override fun onDestroy() { active=false;job?.shutdownNow();networkJob?.shutdownNow(); Engine.worker.execute { ble?.close(); Repository.get(this).log("service_stopped","Monitoramento encerrado") }; Alarm.stop();super.onDestroy() }
    companion object {
        @Volatile var active=false
        @Volatile var bleAuthenticated=false
        fun channels(context: Context) { context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("protection","Proteção SENTINELA",NotificationManager.IMPORTANCE_DEFAULT)) }
        private fun notification(context: Context,text: String): Notification = Notification.Builder(context,"protection").setContentTitle("SENTINELA").setContentText(text).setSmallIcon(android.R.drawable.ic_lock_lock).setOngoing(true).setContentIntent(PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)).build()
        fun notifyResume(context: Context) { channels(context); if(context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) context.getSystemService(NotificationManager::class.java).notify(2,notification(context,"Reiniciado: abra para retomar a proteção")) }
    }
}
