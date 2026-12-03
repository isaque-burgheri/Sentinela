package br.com.sentinela

import android.content.Context
import android.os.BatteryManager
import android.net.ConnectivityManager
import org.json.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection

class RemoteSync(private val context: Context) {
    private val repo=Repository.get(context)
    fun sync() {
        val endpoint=repo.vault.config("endpoint").trimEnd('/')
        val token=repo.vault.config("deviceToken")
        if(endpoint.isBlank() || token.isBlank()) return
        try {
            require(endpoint.startsWith("https://"))
            val cursor=repo.vault.get("sync.cursor","0").toLong()
            val events=repo.dao.after(cursor)
            val pending=JSONArray(repo.vault.get("sync.acks","[]"))
            val installation=repo.vault.get("installation.id").ifBlank {WireAuth.randomHex().also {repo.vault.put("installation.id",it)}}
            val body=JSONObject().put("state",repo.dao.state()?.state ?: "DESARMADO").put("battery",context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)).put("connectivity",if(context.getSystemService(ConnectivityManager::class.java).activeNetwork!=null) "online" else "offline").put("acks",pending).put("events",JSONArray().also { arr -> events.forEach { e -> arr.put(JSONObject().put("id","$installation:${e.id}").put("kind",e.kind).put("detail",repo.vault.open(e.encrypted)).put("timestamp",e.at/1000)) } })
            repo.location()?.let { body.put("location",it) }
            val connection=URL("$endpoint/api/device/sync").openConnection() as HttpsURLConnection
            val requestStarted=android.os.SystemClock.elapsedRealtime()
            val response=try {
                connection.connectTimeout=8000;connection.readTimeout=8000;connection.instanceFollowRedirects=false; connection.requestMethod="POST";connection.setRequestProperty("Authorization","Bearer $token");connection.setRequestProperty("Content-Type","application/json");connection.doOutput=true
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
                check(connection.responseCode==200) { "HTTP ${connection.responseCode}" }; connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            } finally { connection.disconnect() }
            repo.vault.put("sync.acks","[]")
            if(events.isNotEmpty()) repo.vault.put("sync.cursor", events.last().id.toString())
            val commands=response.optJSONArray("commands") ?: JSONArray()
            // Conservative upper bound: reject near-expiry work even on slow networks.
            val serverTime=response.getDouble("server_time")+(android.os.SystemClock.elapsedRealtime()-requestStarted)/1000.0
            for(i in 0 until commands.length()) {
                val c=commands.getJSONObject(i); val id=c.getString("id")
                require(id.length<=128)
                val previous=repo.vault.get("remote.$id")
                if(c.getDouble("expires_at")<=serverTime) { repo.vault.put("remote.$id","expired");repo.log("remote_expired",id);continue }
                if(previous.isBlank()) {
                    repo.vault.put("remote.$id","received")
                    queueAck(id,"received","Recebido no dispositivo")
                    continue
                }
                if(c.optString("status")!="received") {queueAck(id,"received","Recebido no dispositivo");continue}
                if(previous in setOf("executed","failed")) {val result=JSONObject(repo.vault.get("remote.result.$id","{}"));queueAck(id,previous,result.optString("detail","Resultado registrado anteriormente"));continue}
                if(previous=="executing") {repo.vault.put("remote.$id","failed");queueAck(id,"failed","Execução interrompida, resultado desconhecido; efeitos não repetidos");continue}
                if(previous!="received") continue
                // Persist before side effects: a crash cannot replay SMS or other effects.
                repo.vault.put("remote.$id","executing")
                val result=runCatching {
                    val command=Command.valueOf(c.getString("command"))
                    require(command in setOf(Command.ROUBADO,Command.SOS,Command.ESCANDALO,Command.SILENCIO,Command.BLOQUEAR,Command.LOCALIZAR,Command.STATUS,Command.PARAR,Command.VINGANCA))
                    Engine.get(context).execute(command, Authority(Origin.WEB,true,owner=true,reinforced=c.optBoolean("owner_confirmed",false)))
                }.getOrElse { Execution(false,"Comando rejeitado") }
                repo.vault.put("remote.result.$id",JSONObject().put("detail",result.detail).toString())
                repo.vault.put("remote.$id",if(result.ok) "executed" else "failed")
                queueAck(id,if(result.ok) "executed" else "failed",result.detail)
            }
            repo.vault.put("sync.last",System.currentTimeMillis().toString())
        } catch(e: Exception) { repo.log("sync_failed", e.javaClass.simpleName) }
    }
    private fun queueAck(id: String,status: String,detail: String) { val a=JSONArray(repo.vault.get("sync.acks","[]"));if((0 until a.length()).none {a.getJSONObject(it).getString("id")==id && a.getJSONObject(it).getString("status")==status}) a.put(JSONObject().put("id",id).put("status",status).put("detail",detail));repo.vault.put("sync.acks",a.toString()) }
}
