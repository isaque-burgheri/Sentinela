package br.com.sentinela

import android.bluetooth.*
import android.content.Context
import android.annotation.SuppressLint
import java.util.UUID

@SuppressLint("MissingPermission")
class BleLink(private val context: Context) {
    private val repo = Repository.get(context)
    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var tx: BluetoothGattCharacteristic? = null
    private var subscribed=false
    private var descriptorPending=false
    private var connectionStarted=0L
    private var closing=false
    private var session = ""
    private var clientNonce = ""
    private var serverNonce = ""
    private var sent = 0L
    private var received = 0L
    private var lastVerified = 0L
    private var ready = false
    private var retryAt = 0L
    private var heartbeatAt = 0L
    private var armed: Boolean? = null
    private var sentConfig=""
    private val writes = java.util.ArrayDeque<ByteArray>()
    private var writing = false
    private val serviceId = UUID.fromString("6c550001-8d6e-4c68-9f45-7b0000000001")
    private val rxId = UUID.fromString("6c550002-8d6e-4c68-9f45-7b0000000001")
    private val txId = UUID.fromString("6c550003-8d6e-4c68-9f45-7b0000000001")
    private fun key() = WireAuth.hex(repo.vault.config("bleKey"))
    private val callback = object: BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) { Engine.worker.execute {
            if(gatt!==g) return@execute
            if(state==BluetoothProfile.STATE_CONNECTED && status==BluetoothGatt.GATT_SUCCESS) { g.requestMtu(247) }
            else { disconnected(); g.close(); if(gatt===g) gatt=null }
        } }
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { Engine.worker.execute { if(gatt!==g) return@execute; if(status==BluetoothGatt.GATT_SUCCESS && mtu>=247) g.discoverServices() else { repo.log("ble_error","MTU insuficiente"); g.disconnect() } } }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { Engine.worker.execute {
            if(gatt!==g) return@execute
            if(status != BluetoothGatt.GATT_SUCCESS) { g.disconnect(); return@execute }
            val service = g.getService(serviceId) ?: run { g.disconnect(); return@execute }
            rx = service.getCharacteristic(rxId)
            tx = service.getCharacteristic(txId) ?: run { g.disconnect(); return@execute }
            if(g.device.bondState != BluetoothDevice.BOND_BONDED) g.device.createBond()
            // The periodic tick waits for BOND_BONDED before writing the encrypted CCCD.
        } }
        override fun onDescriptorWrite(g: BluetoothGatt,d: BluetoothGattDescriptor,status: Int) { Engine.worker.execute { if(gatt!==g) return@execute; descriptorPending=false; if(status==BluetoothGatt.GATT_SUCCESS) subscribed=true else g.disconnect() } }
        override fun onCharacteristicRead(g: BluetoothGatt,c: BluetoothGattCharacteristic,value: ByteArray,status: Int) { val copy=value.copyOf();Engine.worker.execute { if(gatt===g && status==BluetoothGatt.GATT_SUCCESS && c.uuid==txId) message(String(copy,Charsets.UTF_8)) } }
        @Deprecated("Legacy API") override fun onCharacteristicRead(g: BluetoothGatt,c: BluetoothGattCharacteristic,status: Int) {if(android.os.Build.VERSION.SDK_INT<33) onCharacteristicRead(g,c,c.value,status)}
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) { val copy=value.copyOf(); Engine.worker.execute { if(gatt===g && c.uuid==txId && subscribed) message(String(copy,Charsets.UTF_8)) } }
        @Deprecated("Legacy API") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { if(android.os.Build.VERSION.SDK_INT<33) { val copy=c.value.copyOf(); Engine.worker.execute { if(gatt===g && c.uuid==txId && subscribed) message(String(copy,Charsets.UTF_8)) } } }
        override fun onCharacteristicWrite(g: BluetoothGatt,c: BluetoothGattCharacteristic,status: Int) { Engine.worker.execute { if(gatt!==g) return@execute; writing=false; if(status != BluetoothGatt.GATT_SUCCESS) { disconnected(); g.disconnect() } else pump() } }
    }
    private fun disconnected() { ready=false;ProtectionService.bleAuthenticated=false; session="";serverNonce="";clientNonce="";sentConfig=""; rx=null;tx=null;subscribed=false;descriptorPending=false; writes.clear(); writing=false; armed=null; repo.vault.put("ble.status","Desconectado"); repo.log("ble_disconnect","Conexão encerrada") }
    fun tick() {
        val now=System.currentTimeMillis()
        if(closing) return
        val connected=gatt
        if(connected!=null && !ready && now-connectionStarted>60000) { connected.disconnect();connected.close();gatt=null;disconnected() }
        if(connected!=null && tx!=null && !subscribed && !descriptorPending && connected.device.bondState==BluetoothDevice.BOND_BONDED) {
            val descriptor=tx!!.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
            if(descriptor==null || !connected.setCharacteristicNotification(tx,true)) connected.disconnect()
            else {
                descriptorPending=true
                val success=if(android.os.Build.VERSION.SDK_INT>=33) connected.writeDescriptor(descriptor,BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)==BluetoothStatusCodes.SUCCESS else {descriptor.value=BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;connected.writeDescriptor(descriptor)}
                if(!success) connected.disconnect()
            }
        }
        if(gatt==null && now>=retryAt) {
            retryAt=now+10000
            val address=repo.vault.config("bleAddress")
            if(address.isBlank() || repo.vault.config("bleKey").isBlank()) return
            runCatching { val adapter=context.getSystemService(BluetoothManager::class.java).adapter; check(adapter.isEnabled); connectionStarted=now;gatt=adapter.getRemoteDevice(address).connectGatt(context,false,callback,BluetoothDevice.TRANSPORT_LE) }.onFailure { repo.vault.put("ble.status","Indisponível: ${it.javaClass.simpleName}") }
        }
        if(ready && now-heartbeatAt>5000) { heartbeatAt=now; send("HB"); val desired=repo.dao.state()?.state !in setOf(null,"DESARMADO","RECUPERADO"); if(armed!=desired) { send(if(desired) "ARM" else "DISARM"); armed=desired } }
        if(ready) {
            val config="CONFIG:5000:${repo.vault.config("holdMs","3000")}:${repo.vault.config("doubleMs","400")}:${repo.vault.config("singleGesture","BLOQUEAR")}:${repo.vault.config("doubleGesture","SOS")}:${repo.vault.config("holdGesture","ROUBADO")}"
            if(config!=sentConfig) {send(config);sentConfig=config}
        }
        if(ready && now-lastVerified>20000) { repo.log("ble_timeout","Heartbeat autenticado ausente"); ready=false; gatt?.disconnect() }
        if(repo.dao.state()?.state==ProtectionState.PROTEGIDO.name) {
            if(lastVerified==0L) lastVerified=now
            if(now-lastVerified>20000) Engine.get(context).execute(Command.AFASTAMENTO, Authority(Origin.AUTOMATIC,true))
        }
    }
    private fun enqueue(value: String) { if(writes.size>12) { gatt?.disconnect(); return }; writes.add(value.toByteArray()); pump() }
    private fun pump() {
        if(writing || writes.isEmpty()) return
        val g=gatt ?: return; val c=rx ?: return; val value=writes.removeFirst(); writing=true
        if(android.os.Build.VERSION.SDK_INT>=33) { if(g.writeCharacteristic(c,value,BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)!=BluetoothStatusCodes.SUCCESS) { writing=false; g.disconnect() } }
        else { c.value=value; c.writeType=BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; if(!g.writeCharacteristic(c)) { writing=false; g.disconnect() } }
    }
    private fun send(command: String) { if(!ready) return; val prefix="C|$session|${++sent}|$command"; enqueue("$prefix|${WireAuth.hmac(key(),prefix)}") }
    private fun message(value: String) {
        try {
            require(value.length<=244)
            val p=value.split('|')
            val prefix=value.substringBeforeLast('|')
            require(WireAuth.verify(key(),prefix,p.last()))
            if(p[0]=="HELLO" && p.size==3 && !ready) {
                require(p[1].matches(Regex("[0-9a-f]{32}")))
                if(clientNonce.isNotBlank()) return
                serverNonce=p[1]; clientNonce=WireAuth.randomHex(); session="$serverNonce.$clientNonce"
                val auth="AUTH|$serverNonce|$clientNonce"; enqueue("$auth|${WireAuth.hmac(key(),auth)}"); return
            }
            if(p[0]=="READY" && p.size==3) { require(!ready && p[1]==session && session.isNotBlank()); ready=true;ProtectionService.bleAuthenticated=true; sent=0; received=0; lastVerified=System.currentTimeMillis(); repo.vault.put("ble.status","Autenticado"); repo.log("ble_ready","Sessão autenticada"); return }
            require(ready && p.size==5 && p[0]=="F" && p[1]==session)
            require(p[2].matches(Regex("[1-9][0-9]{0,9}")))
            val counter=p[2].toLong(); require(counter>received && counter<=4294967295L); received=counter; lastVerified=System.currentTimeMillis()
            val command=p[3]
            when {
                command=="HB" -> Unit
                command.startsWith("BATTERY:") -> repo.vault.put("ble.battery",command.substringAfter(':')+" mV (tensão, sem estimativa calibrada)")
                command in setOf("ARMED","DISARMED","CONFIGURED") -> {repo.log("ble_confirm",command); if(closing && command=="DISARMED") finishClose()}
                else -> { val parsed=Command.valueOf(command); require(parsed in setOf(Command.BLOQUEAR,Command.SOS,Command.ROUBADO,Command.STATUS,Command.ESCANDALO,Command.SILENCIO)); val result=Engine.get(context).execute(parsed,Authority(Origin.BLE,true)); send("ACK:$counter:${if(result.ok) "EXECUTED" else "FAILED"}") }
            }
        } catch(e: Exception) { repo.log("ble_rejected",e.javaClass.simpleName) }
    }
    private fun finishClose() { runCatching {gatt?.disconnect();gatt?.close()};gatt=null;disconnected() }
    fun close() { closing=true; if(ready) {send("DISARM");android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({Engine.worker.execute {finishClose()}},2000)} else finishClose() }
}
