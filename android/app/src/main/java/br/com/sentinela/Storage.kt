package br.com.sentinela

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.room.*
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)
    private val key: SecretKey by lazy {
        val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("sentinela-storage", null) as? SecretKey) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("sentinela-storage", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()); generateKey()
        }
    }
    fun seal(value: String): String = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, key); Base64.encodeToString(iv + doFinal(value.toByteArray()), Base64.NO_WRAP) }
    fun open(value: String): String { val bytes = Base64.decode(value, Base64.NO_WRAP); return Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0,12))); String(doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8) } }
    @Synchronized fun get(name: String, default: String = ""): String = prefs.getString(name, null)?.let { open(it) } ?: default
    @Synchronized fun put(name: String, value: String) { check(prefs.edit().putString(name, seal(value)).commit()) }
    fun config(name: String, default: String = "") = get("config.$name", default)
    fun configure(name: String, value: String) = put("config.$name", value)
}
@Entity data class Record(@PrimaryKey(autoGenerate = true) val id: Long = 0, val at: Long, val kind: String, val encrypted: String)
@Entity data class SavedState(@PrimaryKey val id: Int = 1, val state: String, val deadline: Long = 0, val changed: Long = 0)
@Entity data class Replay(@PrimaryKey val channel: String, val counter: Long)
@Dao interface StoreDao {
    @Insert fun record(record: Record): Long
    @Query("SELECT * FROM Record ORDER BY id DESC LIMIT :limit") fun records(limit: Int = 200): List<Record>
    @Query("SELECT * FROM Record WHERE id > :id ORDER BY id LIMIT 100") fun after(id: Long): List<Record>
    @Query("SELECT * FROM SavedState WHERE id = 1") fun state(): SavedState?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun save(state: SavedState)
    @Query("SELECT * FROM Replay WHERE channel = :channel") fun replay(channel: String): Replay?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun replay(value: Replay)
}
@Database(entities = [Record::class, SavedState::class, Replay::class], version = 1, exportSchema = false)
abstract class Store: RoomDatabase() { abstract fun dao(): StoreDao }
class Repository(context: Context) {
    val vault = Vault(context)
    val db = Room.databaseBuilder(context.applicationContext, Store::class.java, "sentinela.db").build()
    val dao get() = db.dao()
    fun log(kind: String, detail: String) = dao.record(Record(at = System.currentTimeMillis(), kind = kind, encrypted = vault.seal(detail)))
    fun location(): JSONObject? = vault.get("last.location").takeIf { it.isNotEmpty() }?.let { JSONObject(it) }
    @Synchronized fun acceptCounter(channel: String, counter: Long): Boolean {
        var accepted = false
        db.runInTransaction { if (counter > (dao.replay(channel)?.counter ?: 0L)) { dao.replay(Replay(channel, counter)); accepted = true } }
        return accepted
    }
    @Synchronized fun reserveSms(parts: Int, limit: Int) {
        val day=System.currentTimeMillis()/86400000
        val budget=JSONObject(vault.get("sms.budget","{}"))
        val used=if(budget.optLong("day")==day) budget.optInt("used") else 0
        check(used+parts<=limit) {"Orçamento diário de SMS esgotado"}
        vault.put("sms.budget",JSONObject().put("day",day).put("used",used+parts).toString())
    }
    companion object {
        @Volatile private var instance: Repository? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: Repository(context).also { instance = it } }
    }
}
