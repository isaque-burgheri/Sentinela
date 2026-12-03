package br.com.sentinela

import android.content.Context
import androidx.room.Room
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class PersistenceTest {
    private lateinit var db: Store
    @Before fun setup() {db=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),Store::class.java).allowMainThreadQueries().build()}
    @After fun close() {db.close()}
    @Test fun `estado e evento sao atomicos em rollback`() {
        try {db.runInTransaction {db.dao().save(SavedState(state="ROUBADO"));db.dao().record(Record(at=1,kind="transition",encrypted="opaque"));error("interrupção")}} catch(_: IllegalStateException) {}
        assertNull(db.dao().state());assertTrue(db.dao().records().isEmpty())
    }
    @Test fun `contador replay persiste no banco independente do canal`() {
        db.dao().replay(Replay("contact-a",42));db.dao().replay(Replay("contact-b",2))
        assertEquals(42L,db.dao().replay("contact-a")!!.counter);assertEquals(2L,db.dao().replay("contact-b")!!.counter)
    }
    @Test fun `retomada preserva prazo original apos reinicio`() {
        db.dao().save(SavedState(state="CONTAGEM_REGRESSIVA",deadline=123000,changed=100000))
        assertEquals(123000L,db.dao().state()!!.deadline)
    }
    @Test fun `receivers sensiveis nao exportados`() {
        val context=RuntimeEnvironment.getApplication() as Context
        val info=context.packageManager.getReceiverInfo(android.content.ComponentName(context,SmsResultReceiver::class.java),0)
        assertFalse(info.exported)
    }
}
