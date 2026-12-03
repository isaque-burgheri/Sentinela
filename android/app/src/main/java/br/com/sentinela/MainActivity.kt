package br.com.sentinela

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager.Authenticators.*
import androidx.biometric.BiometricPrompt
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import org.json.*

class MainActivity: FragmentActivity() {
    private val status=mutableStateOf("Carregando…")
    private val page=mutableStateOf("Início")
    private val settings=mutableStateOf<Map<String,String>>(emptyMap())
    private val history=mutableStateOf("")
    private val scanResults=mutableStateOf<List<String>>(emptyList())
    private var scanCallback: android.bluetooth.le.ScanCallback?=null
    private val permissionLauncher=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        Engine.worker.execute {Alarm.restoreVolumes(applicationContext)}
        setContent { MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFF69E4B3), background=Color(0xFF101419),surface=Color(0xFF1A222C))) {
            Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("SENTINELA",style=MaterialTheme.typography.headlineLarge)
                Text("Proteção pessoal • v0.1.0 experimental",style=MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf("Início","Configurações","Contatos","Histórico","Simulação","Permissões").forEach { name -> FilterChip(page.value==name,{ if(name in listOf("Configurações","Contatos","Histórico")) authenticate { loadSettings(); page.value=name } else page.value=name },{Text(name)}) } }
                when(page.value) {
                    "Início" -> home()
                    "Configurações" -> configuration()
                    "Contatos" -> contacts()
                    "Histórico" -> { Text(history.value); Button(onClick={authenticate { export() }}) { Text("Exportar evidências JSON") } }
                    "Simulação" -> simulation()
                    "Permissões" -> permissions()
                }
            } }
        } }
        refresh()
    }
    override fun onStop() { super.onStop(); stopScan();page.value="Início";settings.value=emptyMap() }
    @android.annotation.SuppressLint("MissingPermission") private fun stopScan() {
        runCatching { scanCallback?.let {getSystemService(android.bluetooth.BluetoothManager::class.java).adapter.bluetoothLeScanner.stopScan(it)} };scanCallback=null
    }
    @android.annotation.SuppressLint("MissingPermission") private fun scanBle() {
        if(checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED) {permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT));return}
        stopScan();scanResults.value=emptyList()
        val callback=object: android.bluetooth.le.ScanCallback() {
            override fun onScanResult(type: Int,result: android.bluetooth.le.ScanResult) { val address=result.device.address;runOnUiThread {if(address !in scanResults.value) scanResults.value=(scanResults.value+address).take(10)} }
            override fun onScanFailed(code: Int) {runOnUiThread {status.value="Busca BLE falhou: $code"}}
        }
        scanCallback=callback
        runCatching {
            val scanner=getSystemService(android.bluetooth.BluetoothManager::class.java).adapter.bluetoothLeScanner ?: error("Ative Bluetooth")
            val filter=android.bluetooth.le.ScanFilter.Builder().setServiceUuid(android.os.ParcelUuid(java.util.UUID.fromString("6c550001-8d6e-4c68-9f45-7b0000000001"))).build()
            scanner.startScan(listOf(filter),android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_POWER).build(),callback)
            Handler(Looper.getMainLooper()).postDelayed({if(scanCallback===callback) stopScan()},15000)
        }.onFailure {status.value="Busca BLE: ${it.message}"}
    }
    private fun authenticate(action: ()->Unit) {
        BiometricPrompt(this,mainExecutor,object: BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { action() }
            override fun onAuthenticationError(code: Int,message: CharSequence) { status.value="Autenticação: $message" }
        }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Autenticar proprietário").setSubtitle("Biometria forte ou bloqueio do aparelho").setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL).build())
    }
    private fun refresh() { Engine.worker.execute {
        try {
            val r=Repository.get(this);val saved=r.dao.state();val battery=getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val summary="Estado: ${saved?.state ?: "DESARMADO"}\nMonitoramento: ${if(ProtectionService.active) "ativo" else "parado"}\nESP32: ${r.vault.get("ble.status","Não configurado")}\nBateria ESP32: ${r.vault.get("ble.battery","Sem leitura")}\nBateria celular: $battery%\nÚltima sincronização: ${r.vault.get("sync.last").toLongOrNull()?.let { java.util.Date(it) } ?: "Nunca"}\nÚltimo teste: ${r.vault.get("last.test","Não realizado")}"
            val logs=r.dao.records().joinToString("\n\n") { "${java.util.Date(it.at)} • ${it.kind}\n${r.vault.open(it.encrypted)}" }
            runOnUiThread { status.value=summary;history.value=logs }
        } catch(e: Exception) { runOnUiThread { status.value="Falha: ${e.javaClass.simpleName}" } }
    } }
    private fun execute(command: Command,reinforced: Boolean=false) { Engine.worker.execute {
        val result=Engine.get(this).execute(command,Authority(Origin.LOCAL,true,true,reinforced))
        runOnUiThread { status.value="${command.name}: ${result.detail}" }
    } }
    @Composable private fun home() {
        Text(status.value)
        Button(onClick={ permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.POST_NOTIFICATIONS)) }) { Text("1. Autorizar Bluetooth e notificações") }
        Button(onClick={authenticate { runCatching { startForegroundService(Intent(this,ProtectionService::class.java)) }.onFailure { status.value=it.message ?: "Falha" } }}) { Text("2. Iniciar monitoramento") }
        Button(onClick={authenticate { Engine.worker.execute { if(!ProtectionService.active || !ProtectionService.bleAuthenticated) runOnUiThread { status.value="Conecte o ESP32 autenticado antes de armar" } else execute(Command.ARMAR) } }}) { Text("3. Armar proteção") }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={authenticate { execute(Command.DESARMAR) }}) {Text("Desarmar")}
            OutlinedButton(onClick={authenticate { execute(Command.CANCELAR) }}) {Text("Cancelar contagem")}
        }
        listOf(Command.BLOQUEAR,Command.ROUBADO,Command.SOS,Command.ESCANDALO,Command.SILENCIO,Command.LOCALIZAR,Command.RECUPERAR).forEach { c -> OutlinedButton(onClick={authenticate { execute(c) }}) { Text(c.name) } }
        var confirm by remember { mutableStateOf(false) }
        OutlinedButton(onClick={authenticate { confirm=true }}) { Text("VINGANCA • protocolo mestre") }
        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Confirmar protocolo mestre")},text={Text("Use somente estando em segurança. Ativa proteção e preserva registros. Apagamento permanece nas ferramentas oficiais. Exige nova autenticação.")},confirmButton={TextButton(onClick={confirm=false;authenticate { execute(Command.VINGANCA,true) }}) {Text("Confirmar e autenticar")}},dismissButton={TextButton(onClick={confirm=false}) {Text("Cancelar")}})
        OutlinedButton(onClick={authenticate { Engine.worker.execute { Engine.get(this).execute(Command.DESARMAR,Authority(Origin.LOCAL,true,true));Repository.get(this).log("monitor_stop_requested","Proprietário autenticado"); runOnUiThread { this@MainActivity.stopService(Intent(this@MainActivity,ProtectionService::class.java));refresh() } } }}) { Text("Parar monitoramento") }
        TextButton(onClick={refresh()}) { Text("Atualizar estado") }
    }
    private fun loadSettings() { Engine.worker.execute {
        val v=Repository.get(this).vault
        val keys=listOf("bleAddress","bleKey","endpoint","deviceToken","countdown","grace","autoAlarm","flash","voice","alarmSeconds","locationSeconds","sim","contacts","singleGesture","doubleGesture","holdGesture","holdMs","doubleMs","smsParts","smsDaily")
        val map=keys.associateWith { v.config(it,when(it) { "contacts"->"[]";"countdown"->"30";"grace"->"12";"alarmSeconds"->"120";"locationSeconds"->"60";"sim"->"-1";"singleGesture"->"BLOQUEAR";"doubleGesture"->"SOS";"holdGesture"->"ROUBADO";"holdMs"->"3000";"doubleMs"->"400";"smsParts"->"6";"smsDaily"->"30";else->"" }) }
        runOnUiThread { settings.value=map };refresh()
    } }
    @Composable private fun configuration() {
        Text("BLE: endereço localiza o acessório; a chave autentica. Provisione a mesma chave de 64 hex por USB e aqui. Não use chaves de exemplo.")
        val edits=remember(settings.value) { mutableStateMapOf<String,String>().apply {putAll(settings.value)} }
        Button(onClick={scanBle()}) {Text("Buscar ESP32 provisionado por 15s")}
        scanResults.value.forEach {address->TextButton(onClick={edits["bleAddress"]=address;stopScan()}) {Text("Selecionar $address (autenticação pela chave)")} }
        listOf("bleAddress" to "Endereço BLE (AA:BB:CC:DD:EE:FF)","bleKey" to "Chave BLE (64 hex)","endpoint" to "Backend HTTPS", "deviceToken" to "Token do dispositivo", "countdown" to "Contagem (10–300s)","grace" to "Tolerância após timeout (5–120s)","alarmSeconds" to "Duração alarme (5–300s)","locationSeconds" to "Intervalo localização (30–3600s)","sim" to "ID assinatura SIM (-1 padrão)","voice" to "Mensagem de voz","singleGesture" to "Um clique (comando)","doubleGesture" to "Dois cliques (comando)","holdGesture" to "Pressão longa (comando)","holdMs" to "Pressão longa (1000–10000 ms)","doubleMs" to "Janela duplo clique (200–1000 ms)","smsParts" to "Limite segmentos por SMS (1–10)","smsDaily" to "Limite diário de segmentos (1–200)").forEach { (key,label) ->
            OutlinedTextField(edits[key] ?: "",{edits[key]=it},label={Text(label)},modifier=Modifier.fillMaxWidth(),visualTransformation=if(key in setOf("bleKey","deviceToken")) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
        }
        listOf("autoAlarm" to "Escândalo automático (avalie risco de violência)","flash" to "Piscar lanterna uma vez a cada 2 segundos").forEach { (key,label) -> var checked by remember(settings.value) {mutableStateOf(edits[key]=="true")}; Row { Checkbox(checked,{checked=it;edits[key]=it.toString()});Text(label) } }
        Button(onClick={authenticate { Engine.worker.execute { try {
            edits["bleKey"]?.takeIf { it.isNotBlank() }?.let { WireAuth.hex(it) }
            require(edits["bleAddress"].isNullOrBlank() || android.bluetooth.BluetoothAdapter.checkBluetoothAddress(edits["bleAddress"]))
            val endpoint=edits["endpoint"] ?: "";require(endpoint.isBlank() || (java.net.URI(endpoint).scheme=="https" && java.net.URI(endpoint).host!=null))
            for((key,range) in listOf("countdown" to 10..300,"grace" to 5..120,"alarmSeconds" to 5..300,"locationSeconds" to 30..3600)) require(edits[key]!!.toInt() in range)
            for((key,range) in listOf("holdMs" to 1000..10000,"doubleMs" to 200..1000,"smsParts" to 1..10,"smsDaily" to 1..200)) require(edits[key]!!.toInt() in range)
            for(key in listOf("singleGesture","doubleGesture","holdGesture")) require(edits[key] in setOf("BLOQUEAR","SOS","ROUBADO","STATUS","ESCANDALO","SILENCIO","NONE"))
            edits["sim"]!!.toInt(); require((edits["voice"] ?: "").length<=300)
            edits.filterKeys { it!="contacts" }.forEach { (k,v)->Repository.get(this).vault.configure(k,v) };Repository.get(this).log("settings_changed","Proprietário autenticado");runOnUiThread {status.value="Salvo; reinicie monitoramento para trocar acessório";page.value="Início"}
        } catch(e: Exception) {runOnUiThread {status.value="Configuração inválida: ${e.message}";page.value="Início"}} } }}) {Text("Salvar com autenticação")}
    }
    @Composable private fun contacts() {
        var number by remember { mutableStateOf("") };var key by remember {mutableStateOf("")};var commands by remember {mutableStateOf("STATUS,LOCALIZAR,BLOQUEAR,ESCANDALO,SILENCIO,SOS,ROUBADO")}
        Text("Cadastre o número +55… e os comandos permitidos. O contato envia apenas STATUS, LOCALIZAR, BLOQUEAR, ESCANDALO ou SILENCIO. A autorização usa o número: falsificação de remetente e troca de SIM são riscos. Chave abaixo é opcional para SMS assinado avançado.")
        OutlinedTextField(number,{number=it},label={Text("Número E.164")})
        OutlinedTextField(key,{key=it},label={Text("Chave HMAC 64 hex")},visualTransformation=PasswordVisualTransformation())
        TextButton(onClick={key=WireAuth.randomHex()+WireAuth.randomHex()}) {Text("Gerar chave aleatória")}
        // Reveal only deliberately to permit secure out-of-band enrollment.
        var reveal by remember {mutableStateOf(false)}
        TextButton(onClick={authenticate {reveal=!reveal}}) {Text("Mostrar/ocultar chave para cadastro")};if(reveal) Text(key)
        OutlinedTextField(commands,{commands=it},label={Text("Comandos permitidos, separados por vírgulas")})
        Button(onClick={authenticate { val n=number;val k=key.ifBlank {WireAuth.randomHex()+WireAuth.randomHex()};val cs=commands;Engine.worker.execute {try {
            require(n.matches(Regex("\\+[1-9][0-9]{7,14}")));WireAuth.hex(k)
            val allowed=cs.split(',').map {Command.valueOf(it.trim())};require(allowed.all {it in setOf(Command.STATUS,Command.LOCALIZAR,Command.BLOQUEAR,Command.ESCANDALO,Command.SILENCIO,Command.SOS,Command.ROUBADO,Command.PARAR)})
            val r=Repository.get(this);val old=JSONArray(r.vault.config("contacts","[]"));require(old.length()<10)
            val arr=JSONArray();for(i in 0 until old.length()) if(old.getJSONObject(i).getString("number")!=n) arr.put(old.getJSONObject(i))
            arr.put(JSONObject().put("number",n).put("key",k).put("alerts",true).put("commands",JSONArray(allowed.map {it.name})));r.vault.configure("contacts",arr.toString());r.log("contact_added","Contato autorizado alterado");loadSettings()
        } catch(e: Exception) {runOnUiThread {status.value="Contato inválido";page.value="Início"}} } }}) {Text("Cadastrar / substituir")}
        val list=JSONArray(settings.value["contacts"] ?: "[]")
        for(i in 0 until list.length()) { val c=list.getJSONObject(i);Text(c.getString("number"));OutlinedButton(onClick={authenticate { Engine.worker.execute {val arr=JSONArray();for(j in 0 until list.length()) if(i!=j) arr.put(list.getJSONObject(j));Repository.get(this).vault.configure("contacts",arr.toString());Repository.get(this).log("contact_revoked","Contato revogado");loadSettings()} }}) {Text("Revogar")}}
    }
    @Composable private fun simulation() {
        var result by remember {mutableStateOf("Simulação não altera proteção, não envia SMS e não executa ações.")}
        Text(result)
        listOf(Command.AFASTAMENTO,Command.CONFIRMAR_AFASTAMENTO,Command.ROUBADO,Command.SOS,Command.VINGANCA,Command.ESCANDALO).forEach {c -> OutlinedButton(onClick={Engine.worker.execute {val text=Engine.get(this).simulate(c);Repository.get(this).vault.put("last.test","Simulação ${c.name}: ${java.util.Date()}");runOnUiThread {result=text}}}) {Text("Simular ${c.name}")} }
        listOf("Sem internet","BLE perdido","Desconexão temporária","Bateria baixa","SMS inválido").forEach { scenario -> OutlinedButton(onClick={result=Simulation.scenario(scenario)}) { Text(scenario) } }
        Button(onClick={authenticate {Alarm.start(this,5);result="Teste físico de áudio local: 5 segundos. Nenhum SMS enviado."}}) {Text("Ouvir sirene por 5s")}
        TextButton(onClick={authenticate {Alarm.stop()}}) {Text("Parar teste")}
    }
    @Composable private fun permissions() {
        Text("Permissões reais dependem do Android/HyperOS. SMS pode exigir allowlist do instalador. Não há root nem sobrevivência garantida após force-stop.")
        listOf(Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.POST_NOTIFICATIONS,Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_BACKGROUND_LOCATION,Manifest.permission.SEND_SMS,Manifest.permission.RECEIVE_SMS,Manifest.permission.CAMERA).forEach { p -> Text("${p.substringAfterLast('.')}: ${if(checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED) "autorizada" else "pendente"}") }
        Button(onClick={permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))}) {Text("Localização durante uso")}
        Button(onClick={permissionLauncher.launch(arrayOf(Manifest.permission.SEND_SMS,Manifest.permission.RECEIVE_SMS,Manifest.permission.CAMERA))}) {Text("SMS e lanterna")}
        Button(onClick={startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))}) {Text("Ajustes: localização sempre / bateria / autoinício")}
        Button(onClick={startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,ComponentName(this,AdminReceiver::class.java)).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,"SENTINELA usará somente bloqueio de tela. Nenhum apagamento."))}) {Text("Autorizar bloqueio de tela")}
    }
    private val exportLauncher=registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) Engine.worker.execute {
            val repo=Repository.get(this)
            val arr=JSONArray()
            repo.dao.records(10000).reversed().forEach {
                arr.put(JSONObject().put("id",it.id).put("timestamp",it.at).put("kind",it.kind).put("detail",repo.vault.open(it.encrypted)))
            }
            contentResolver.openOutputStream(uri)?.use { it.write(JSONObject().put("format","sentinela-evidence-v1").put("events",arr).toString(2).toByteArray()) }
            repo.log("export","JSON exportado pelo proprietário")
        }
    }
    private fun export() {exportLauncher.launch("sentinela-evidencias-${System.currentTimeMillis()}.json")}
}
