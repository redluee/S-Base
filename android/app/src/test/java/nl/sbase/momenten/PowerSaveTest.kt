package nl.sbase.momenten

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import nl.sbase.momenten.backup.heldByPowerSave
import nl.sbase.momenten.backup.powerSaveChanges
import nl.sbase.momenten.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PowerSaveTest {
    @Test
    fun `battery saver holds the backup only when the owner asked for it`() {
        assertFalse(heldByPowerSave(Settings(), powerSave = true))
        assertFalse(heldByPowerSave(Settings(pauseOnPowerSave = true), powerSave = false))
        assertTrue(heldByPowerSave(Settings(pauseOnPowerSave = true), powerSave = true))
    }

    @Test
    fun `switching battery saver is noticed`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val power = shadowOf(context.getSystemService(PowerManager::class.java))
        val seen = ArrayList<Boolean>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        scope.launch { context.powerSaveChanges().collect { seen += it } }
        listOf(true, false).forEach {
            power.setIsPowerSaveMode(it)
            context.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            shadowOf(Looper.getMainLooper()).idle()
        }
        scope.cancel()
        assertEquals(listOf(true, false), seen.distinct())
    }
}
