#include <Arduino.h>
#include <NimBLEDevice.h>
#include <Preferences.h>
#include <mbedtls/md.h>
#include <esp_system.h>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>

// External LED and transistor-driven motor; do not connect a motor to a GPIO.
constexpr int BUTTON = 4, LED = 5, MOTOR = 6, BATTERY = 0;
constexpr char SERVICE[] = "6c550001-8d6e-4c68-9f45-7b0000000001";
constexpr char RX_UUID[] = "6c550002-8d6e-4c68-9f45-7b0000000001";
constexpr char TX_UUID[] = "6c550003-8d6e-4c68-9f45-7b0000000001";
Preferences prefs;
NimBLEServer* server;
NimBLECharacteristic* tx;
QueueHandle_t inbox;
struct Packet { char text[245]; };
volatile bool connected = false, newConnection = false, disconnected = false;
volatile uint16_t connectionHandle = 0;
uint8_t secret[32];
bool provisioned = false, authenticated = false, armed = false;
String serverNonce, session, serialLine;
uint32_t txCounter = 0, rxCounter = 0, heartbeatMs = 5000, holdMs = 3000, doubleMs = 400;
uint32_t lastRx = 0, lastTx = 0, lastHello = 0, lastWarning = 0;
uint8_t badPackets = 0, warnings = 0;
String singleCommand = "BLOQUEAR", doubleCommand = "SOS", holdCommand = "ROUBADO";
struct Pending { uint32_t counter = 0, created = 0; } pending[8];
uint32_t effectStart = 0;
uint8_t effect = 0;

bool hexString(const String& s, size_t size) {
    if (s.length() != size) return false;
    for (unsigned i = 0; i < size; i++) if (!((s[i] >= '0' && s[i] <= '9') || (s[i] >= 'a' && s[i] <= 'f'))) return false;
    return true;
}
String hex(const uint8_t* bytes, size_t size) {
    static const char digits[] = "0123456789abcdef";
    String result; result.reserve(size * 2);
    for (unsigned i = 0; i < size; i++) { result += digits[bytes[i] >> 4]; result += digits[bytes[i] & 15]; }
    return result;
}
String mac(const String& value) {
    uint8_t out[32];
    mbedtls_md_hmac(mbedtls_md_info_from_type(MBEDTLS_MD_SHA256), secret, sizeof(secret),
                    reinterpret_cast<const uint8_t*>(value.c_str()), value.length(), out);
    return hex(out, sizeof(out));
}
bool equalMac(const String& a, const String& b) {
    if (a.length() != 64 || b.length() != 64) return false;
    volatile uint8_t difference = 0;
    for (unsigned i = 0; i < 64; i++) difference |= a[i] ^ b[i];
    return difference == 0;
}
void publish(const String& body) {
    String data = body + "|" + mac(body);
    tx->setValue(data.c_str());
    if (connected) tx->notify(); // Notification means transmission only, never execution.
}
void feedback(uint8_t kind) { effect = kind; effectStart = millis(); }
void updateFeedback(uint32_t now) {
    uint32_t elapsed = now - effectStart;
    bool on = effect == 1 ? (elapsed < 80 || (elapsed >= 200 && elapsed < 280)) : effect == 2 && elapsed < 600;
    digitalWrite(LED, on); digitalWrite(MOTOR, on);
    if (elapsed > 700) effect = 0;
}
void sendFrame(const String& command, bool needsAck = false) {
    if (!connected || !authenticated || txCounter == UINT32_MAX) { if(needsAck) feedback(2); return; }
    if(needsAck) {
        bool available = false;
        for(auto& p : pending) if(!p.counter) { available = true; break; }
        if(!available) { feedback(2); return; }
    }
    const uint32_t counter = ++txCounter;
    publish("F|" + session + "|" + String(counter) + "|" + command);
    if(needsAck) for(auto& p : pending) if(!p.counter) { p.counter = counter; p.created = millis(); break; }
}
bool decimal(const String& text, uint32_t& value) {
    if(text.isEmpty() || text.length() > 10 || (text.length() > 1 && text[0] == '0')) return false;
    uint64_t number = 0;
    for(unsigned i=0; i<text.length(); i++) { if(text[i]<'0'||text[i]>'9')return false; number=number*10+(text[i]-'0'); }
    if(number>UINT32_MAX)return false; value=static_cast<uint32_t>(number);return true;
}
bool allowedGesture(const String& value) {
    return value == "BLOQUEAR" || value == "SOS" || value == "ROUBADO" || value == "STATUS" || value == "ESCANDALO" || value == "SILENCIO" || value == "NONE";
}
void invalid() {
    if(++badPackets >= 8 && connected) server->disconnect(connectionHandle);
}
void configure(const String& command) {
    String fields[7]; int start = 0;
    for(int i=0; i<7; i++) {
        int end=command.indexOf(':',start);
        if(i<6 && end<0) { invalid();return; }
        if(i==6 && end>=0) { invalid();return; }
        fields[i]=end<0?command.substring(start):command.substring(start,end);start=end+1;
    }
    uint32_t hb,h,d;
    if(!decimal(fields[1],hb)||!decimal(fields[2],h)||!decimal(fields[3],d)||hb<2000||hb>30000||h<1000||h>10000||d<200||d>1000||!allowedGesture(fields[4])||!allowedGesture(fields[5])||!allowedGesture(fields[6])) { invalid();return; }
    heartbeatMs=hb;holdMs=h;doubleMs=d;singleCommand=fields[4];doubleCommand=fields[5];holdCommand=fields[6];
    prefs.putUInt("hb",hb);prefs.putUInt("hold",h);prefs.putUInt("double",d);
    prefs.putString("single",singleCommand);prefs.putString("two",doubleCommand);prefs.putString("long",holdCommand);
    sendFrame("CONFIGURED");
}
void receive(const String& data) {
    if(!provisioned || data.length()>244) { invalid(); return; }
    int tagAt=data.lastIndexOf('|');
    if(tagAt<0 || !equalMac(mac(data.substring(0,tagAt)),data.substring(tagAt+1))) { invalid();return; }
    String body=data.substring(0,tagAt);
    if(!authenticated) {
        String prefix="AUTH|"+serverNonce+"|";
        if(!body.startsWith(prefix)) { invalid();return; }
        String clientNonce=body.substring(prefix.length());
        if(!hexString(clientNonce,32)) { invalid();return; }
        session=serverNonce+"."+clientNonce;authenticated=true;lastRx=millis();badPackets=0;
        publish("READY|"+session);sendFrame("BATTERY:"+String(analogReadMilliVolts(BATTERY)*2));return;
    }
    String prefix="C|"+session+"|";
    if(!body.startsWith(prefix)) { invalid();return; }
    int counterEnd=body.indexOf('|',prefix.length());
    uint32_t counter;
    if(counterEnd<0 || !decimal(body.substring(prefix.length(),counterEnd),counter) || counter<=rxCounter) { invalid();return; }
    String command=body.substring(counterEnd+1);
    rxCounter=counter;lastRx=millis();warnings=0;badPackets=0;
    if(command=="HB") return;
    if(command=="ARM") { armed=true;sendFrame("ARMED");return; }
    if(command=="DISARM") { armed=false;sendFrame("DISARMED");return; }
    if(command.startsWith("CONFIG:")) { configure(command);return; }
    if(command.startsWith("ACK:")) {
        int separator=command.indexOf(':',4);uint32_t ack;
        if(separator<0||!decimal(command.substring(4,separator),ack)) { invalid();return; }
        String status=command.substring(separator+1);
        if(status!="EXECUTED"&&status!="FAILED") { invalid();return; }
        for(auto& p:pending) if(p.counter==ack) { p.counter=0;feedback(status=="EXECUTED"?1:2);return; }
        // A delayed or duplicate ACK never produces a success signal.
        return;
    }
    invalid();
}
class ServerCallbacks : public NimBLEServerCallbacks {
    void onConnect(NimBLEServer* srv, NimBLEConnInfo& info) override {
        connectionHandle=info.getConnHandle();connected=true;newConnection=true;
        srv->updateConnParams(info.getConnHandle(),80,160,4,600);
    }
    void onDisconnect(NimBLEServer*, NimBLEConnInfo&, int) override {
        connected=false;disconnected=true;
    }
};
class RxCallbacks : public NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic* characteristic, NimBLEConnInfo& info) override {
        // Link encryption plus application HMAC. Just Works alone is not trusted.
        if(!info.isEncrypted())return;
        std::string value=characteristic->getValue();
        if(value.size()>244)return;
        Packet packet{};memcpy(packet.text,value.data(),value.size());
        if(value.find('\0') != std::string::npos)return;
        xQueueSend(inbox,&packet,0);
    }
};
void serialProvision() {
    while(Serial.available()) {
        char c=Serial.read();
        if(c=='\r')continue;
        if(c!='\n') { if(serialLine.length()<100)serialLine+=c;else serialLine="";continue; }
        if(digitalRead(BUTTON)!=LOW) Serial.println("Hold external button while provisioning/revoking.");
        else if(serialLine.startsWith("KEY ")&&hexString(serialLine.substring(4),64)) {
            for(unsigned i=0;i<32;i++) secret[i]=strtoul(serialLine.substring(4+i*2,6+i*2).c_str(),nullptr,16);
            prefs.putBytes("key",secret,sizeof(secret));Serial.println("Key saved. Restarting; key never echoed.");delay(100);ESP.restart();
        } else if(serialLine=="REVOKE") { prefs.remove("key");NimBLEDevice::deleteAllBonds();Serial.println("Revoked.");delay(100);ESP.restart(); }
        else Serial.println("Expected KEY <64 lowercase hex> or REVOKE. Input not echoed.");
        serialLine="";
    }
}
void updateButton(uint32_t now) {
    static bool rawPrevious=false, pressed=false, holdSent=false;
    static uint32_t changed=0, pressedAt=0, releasedAt=0;
    static uint8_t clicks=0;
    bool raw=digitalRead(BUTTON)==LOW;
    if(raw!=rawPrevious) { rawPrevious=raw;changed=now; }
    if(now-changed>=30 && raw!=pressed) {
        pressed=raw;
        if(pressed) { pressedAt=now;holdSent=false; }
        else if(!holdSent) { clicks++;releasedAt=now; }
    }
    if(pressed&&!holdSent&&now-pressedAt>=holdMs) {
        holdSent=true;clicks=0;if(holdCommand!="NONE")sendFrame(holdCommand,true);
    }
    if(!pressed&&clicks&&now-releasedAt>=doubleMs) {
        const String& command=clicks>=2?doubleCommand:singleCommand;
        if(command!="NONE")sendFrame(command,true);clicks=0;
    }
}
void setup() {
    pinMode(BUTTON,INPUT_PULLUP);pinMode(LED,OUTPUT);pinMode(MOTOR,OUTPUT);digitalWrite(MOTOR,LOW);digitalWrite(LED,LOW);
    analogReadResolution(12);analogSetPinAttenuation(BATTERY,ADC_11db);
    Serial.begin(115200);prefs.begin("sentinela",false);
    provisioned=prefs.getBytesLength("key")==sizeof(secret);
    if(provisioned)prefs.getBytes("key",secret,sizeof(secret));
    heartbeatMs=prefs.getUInt("hb",5000);holdMs=prefs.getUInt("hold",3000);doubleMs=prefs.getUInt("double",400);
    singleCommand=prefs.getString("single","BLOQUEAR");doubleCommand=prefs.getString("two","SOS");holdCommand=prefs.getString("long","ROUBADO");
    inbox=xQueueCreate(12,sizeof(Packet));
    NimBLEDevice::init("SENTINELA-C3");NimBLEDevice::setMTU(247);
    NimBLEDevice::setSecurityAuth(true,false,true);NimBLEDevice::setSecurityIOCap(BLE_HS_IO_NO_INPUT_OUTPUT);
    NimBLEDevice::setPower(ESP_PWR_LVL_N6);
    server=NimBLEDevice::createServer();server->setCallbacks(new ServerCallbacks());
    auto* service=server->createService(SERVICE);
    tx=service->createCharacteristic(TX_UUID,NIMBLE_PROPERTY::READ|NIMBLE_PROPERTY::READ_ENC|NIMBLE_PROPERTY::NOTIFY,244);
    auto* rx=service->createCharacteristic(RX_UUID,NIMBLE_PROPERTY::WRITE|NIMBLE_PROPERTY::WRITE_ENC,244);rx->setCallbacks(new RxCallbacks());
    service->start();auto* adv=NimBLEDevice::getAdvertising();adv->enableScanResponse(true);adv->addServiceUUID(SERVICE);adv->setName("SENTINELA-C3");adv->setMinInterval(800);adv->setMaxInterval(1600);
    if(provisioned)adv->start();
    Serial.println(provisioned?"SENTINELA ready; secret not printed.":"Not provisioned. Hold GPIO4 button and send KEY <64 lowercase hex> over USB.");
}
void loop() {
    uint32_t now=millis();serialProvision();
    if(disconnected) { disconnected=false;authenticated=false;session="";for(auto& p:pending)p.counter=0;if(provisioned)NimBLEDevice::getAdvertising()->start(); }
    if(newConnection) {
        newConnection=false;authenticated=false;txCounter=rxCounter=0;badPackets=0;
        uint8_t random[16];esp_fill_random(random,sizeof(random));serverNonce=hex(random,sizeof(random));lastHello=now-2000;
    }
    if(connected&&!authenticated&&now-lastHello>=2000) { publish("HELLO|"+serverNonce);lastHello=now; }
    Packet packet;
    while(xQueueReceive(inbox,&packet,0)==pdTRUE)receive(String(packet.text));
    if(authenticated&&connected&&now-lastTx>=heartbeatMs) {
        sendFrame("HB");lastTx=now;
        static uint8_t readings=0;if(++readings>=12) { readings=0;sendFrame("BATTERY:"+String(analogReadMilliVolts(BATTERY)*2)); }
    }
    if(armed&&now-lastRx>heartbeatMs*3&&warnings<6&&now-lastWarning>10000) { feedback(2);lastWarning=now;warnings++; }
    for(auto& p:pending)if(p.counter&&now-p.created>30000) { p.counter=0;feedback(2); }
    updateButton(now);updateFeedback(now);delay(10);
}
