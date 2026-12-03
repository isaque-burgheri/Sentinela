package br.com.sentinela

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.app.admin.DeviceAdminReceiver
import android.content.*
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.location.*
import android.media.*
import android.os.*
import android.speech.tts.TextToSpeech
import android.telephony.SmsManager
import org.json.*
import java.util.Locale

class AdminReceiver: DeviceAdminReceiver()
class Effects(private val context: Context) {
    private val repo = Repository.get(context)
    fun perform(action: String): Execution = try {
        when(action) {
            "lock" -> { val dpm = context.getSystemService(DevicePolicyManager::class.java); val admin = ComponentName(context, AdminReceiver::class.java); check(dpm.isAdminActive(admin)) { "Ative administrador para bloqueio" }; dpm.lockNow(); Execution(true,"Tela bloqueada pela API") }
            "alarm" -> { check(ProtectionService.active) { "Inicie proteção no aplicativo para permitir áudio em segundo plano" }; Alarm.start(context); Execution(true,"Sirene local iniciada") }
            "silence" -> { Alarm.stop(); Execution(true,"Alarme encerrado e volume restaurado") }
            "locate" -> locate()
            "alert" -> alerts()
            else -> Execution(false,"Ação desconhecida")
        }.also { repo.log("effect", "$action: ${it.ok}; ${it.detail}") }
    } catch(e: Exception) { Execution(false,"$action: ${e.message}").also { repo.log("effect_failed", "$action: ${e.javaClass.simpleName}") } }
    fun locate(): Execution {
        check(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) { "Autorize localização precisa" }
        val manager = context.getSystemService(LocationManager::class.java)
        val provider = if (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
        check(manager.isProviderEnabled(provider)) { "Localização desligada; última leitura preservada" }
        manager.getCurrentLocation(provider, CancellationSignal(), context.mainExecutor) { fix ->
            Engine.worker.execute {
                if (fix != null) {
                    val obj = JSONObject().put("latitude",fix.latitude).put("longitude",fix.longitude).put("accuracy",fix.accuracy).put("timestamp",fix.time/1000)
                    repo.vault.put("last.location", obj.toString()); repo.log("location", obj.toString())
                } else repo.log("location_unavailable", "Sem leitura nova")
            }
        }
        return Execution(true, "Solicitação de localização aceita; leitura confirmada no histórico quando disponível")
    }
    fun alerts(): Execution {
        val now = System.currentTimeMillis()
        val last = repo.vault.get("last.alert", "0").toLong()
        if (now-last < 300_000) return Execution(false,"Alerta limitado a um lote a cada cinco minutos")
        val contacts = JSONArray(repo.vault.config("contacts", "[]"))
        if (contacts.length() == 0) return Execution(false,"Nenhum contato cadastrado")
        check(context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) { "SMS não autorizado; registro disponível para sincronização web" }
        repo.vault.put("last.alert", now.toString())
        var count = 0
        for (i in 0 until contacts.length()) {
            val c = contacts.getJSONObject(i)
            if (c.optBoolean("alerts",true)) { sendSms(c.getString("number"), emergencyText()); count++ }
        }
        repo.log("internet_alert", "Ocorrência registrada para painel na próxima sincronização")
        return Execution(count>0,"$count SMS submetidos ao modem; resultado de envio no histórico")
    }
    fun statusText(): String {
        val battery = context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val loc = repo.location()
        val where = if(loc == null) "Localização indisponível" else "Última leitura (${java.util.Date(loc.getLong("timestamp")*1000)}, precisão ${loc.optDouble("accuracy")}m): https://maps.google.com/?q=${loc.getDouble("latitude")},${loc.getDouble("longitude")}"
        return "SENTINELA ${repo.dao.state()?.state ?: "DESARMADO"}; bateria $battery%. $where"
    }
    private fun emergencyText() = "ALERTA SENTINELA: possível furto/afastamento; posso estar impossibilitado de pedir ajuda. ${statusText()}. Ocorrência: ${java.util.Date()}. Comandos: ESCANDALO, LOCALIZAR, BLOQUEAR, SILENCIO, STATUS. Envie apenas o nome do comando a partir do número cadastrado. Em suspeita de violência: Polícia 190 / SAMU 192. Não confronte suspeitos."
    @Synchronized fun sendSms(number: String, text: String) {
        val requested = repo.vault.config("sim", "-1").toInt()
        val manager = context.getSystemService(SmsManager::class.java).let { if (requested >= 0) it.createForSubscriptionId(requested) else it }
        val limit=repo.vault.config("smsParts","6").toInt().coerceIn(1,10)
        var clipped=text.take(1500)
        while(manager.divideMessage(clipped).size>limit && clipped.isNotEmpty()) clipped=clipped.dropLast(1)
        val parts = manager.divideMessage(clipped)
        repo.reserveSms(parts.size,repo.vault.config("smsDaily","30").toInt().coerceIn(1,200))
        if(clipped!=text) repo.log("sms_truncated","Mensagem reduzida ao limite de $limit segmentos; dados prioritários no início")
        val intents = ArrayList<android.app.PendingIntent>()
        parts.indices.forEach { index ->
            intents.add(android.app.PendingIntent.getBroadcast(context, (System.nanoTime()+index).toInt(), Intent(context, SmsResultReceiver::class.java).setAction("sentinela.SMS_SENT"), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_ONE_SHOT))
        }
        manager.sendMultipartTextMessage(number, null, parts, intents, null)
    }
}
class SmsResultReceiver: BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { val code = resultCode; val pending = goAsync(); Engine.worker.execute { try { Repository.get(context).log("sms_modem", if(code == android.app.Activity.RESULT_OK) "Enviado pela rede; entrega ao destinatário não confirmada" else "Falha código $code") } finally { pending.finish() } } }
}
object Alarm {
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var voicePlayer: MediaPlayer? = null
    private var speechReady=false
    private var context: Context? = null
    private val handler = Handler(Looper.getMainLooper())
    private var original = mutableMapOf<Int,Int>()
    private var audio: AudioManager? = null
    private var camera: CameraManager? = null
    private var cameraId: String? = null
    private var torchOn = false
    private var until = 0L
    private val flash = object: Runnable { override fun run() {
        if(player == null) return
        if(SystemClock.elapsedRealtime() > until) { stop(); return }
        val battery=context?.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val hot=(battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0) ?: 0)>=450
        val low=(battery?.getIntExtra(BatteryManager.EXTRA_LEVEL,100) ?: 100)<=5
        if((battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0) ?: 0)>=500) {stop();return}
        torchOn = !torchOn && !hot && !low
        runCatching { cameraId?.let { camera?.setTorchMode(it, torchOn) } }
        handler.postDelayed(this,1000)
    } }
    private val speak = object: Runnable { override fun run() {
        val ctx=context ?: return
        if(player==null) return
        val message=Repository.get(ctx).vault.config("voice").ifBlank {"ATENÇÃO! ESTE CELULAR FOI ROUBADO! ESTE APARELHO ESTÁ SENDO RASTREADO!"}
        if(!speechReady || tts?.speak(message,TextToSpeech.QUEUE_FLUSH,null,"warning")!=TextToSpeech.SUCCESS) {
            voicePlayer?.release()
            voicePlayer=MediaPlayer.create(ctx,R.raw.warning).apply { setOnCompletionListener { it.release();voicePlayer=null;player?.setVolume(1f,1f) };player?.setVolume(.2f,.2f);start() }
        }
        handler.postDelayed(this,20000)
    } }
    @Synchronized fun start(ctx: Context, duration: Int? = null) {
        if(player != null) return
        restoreVolumes(ctx)
        try {
        context = ctx.applicationContext
        val repo = Repository.get(ctx)
        audio = ctx.getSystemService(AudioManager::class.java)
        listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_ALARM).forEach { stream -> original[stream] = audio!!.getStreamVolume(stream) }
        val previous=JSONObject();original.forEach {(stream,level)->previous.put(stream.toString(),level)};repo.vault.put("alarm.previousVolume",previous.toString())
        original.keys.forEach {stream-> runCatching { audio!!.setStreamVolume(stream, audio!!.getStreamMaxVolume(stream), 0) } }
        player = MediaPlayer.create(ctx, br.com.sentinela.R.raw.siren).apply { isLooping = true; start() }
        until = SystemClock.elapsedRealtime() + (duration ?: repo.vault.config("alarmSeconds","120").toInt().coerceIn(5,300))*1000
        if (repo.vault.config("flash","false") == "true" && ctx.checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) {
            camera = ctx.getSystemService(CameraManager::class.java)
            cameraId = camera?.cameraIdList?.firstOrNull { camera!!.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE)==true }
        }
        handler.post(flash)
        handler.post {
            if(player==null) return@post
            tts = TextToSpeech(ctx) { status ->
                if(status==TextToSpeech.SUCCESS) {
                    val voice=tts?.voices?.firstOrNull {it.locale.language=="pt" && !it.isNetworkConnectionRequired}
                    speechReady=voice!=null && tts?.setVoice(voice)==TextToSpeech.SUCCESS
                    tts?.setOnUtteranceProgressListener(object: android.speech.tts.UtteranceProgressListener() {
                        override fun onStart(id: String?) {handler.post {player?.setVolume(.2f,.2f)}}
                        override fun onDone(id: String?) {handler.post {player?.setVolume(1f,1f)}}
                        @Deprecated("Legacy") override fun onError(id: String?) {speechReady=false;handler.post {player?.setVolume(1f,1f)}}
                    })
                }
            }
            handler.postDelayed(speak,1500)
        }
        } catch(e: Exception) {stop();throw e}
    }
    @Synchronized fun restoreVolumes(ctx: Context) {
        if(player!=null) return
        val repo=Repository.get(ctx)
        val saved=repo.vault.get("alarm.previousVolume")
        if(saved.isBlank()) return
        val map=JSONObject(saved);val manager=ctx.getSystemService(AudioManager::class.java)
        map.keys().forEach {key->runCatching {manager.setStreamVolume(key.toInt(),map.getInt(key),0)}}
        repo.vault.put("alarm.previousVolume","");repo.log("volume_restored","Volumes anteriores ao alarme restaurados após interrupção")
    }
    @Synchronized fun stop() {
        handler.removeCallbacks(flash);handler.removeCallbacks(speak); runCatching { cameraId?.let { camera?.setTorchMode(it,false) } }; cameraId=null
        player?.stop(); player?.release(); player=null; tts?.stop(); tts?.shutdown(); tts=null
        voicePlayer?.stop();voicePlayer?.release();voicePlayer=null;speechReady=false
        original.forEach { (stream,level) -> runCatching { audio?.setStreamVolume(stream,level,0) } }; original.clear()
        context?.let { Repository.get(it).vault.put("alarm.previousVolume","") };context=null
    }
}
