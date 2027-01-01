package nl.sbase.app

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import nl.sbase.app.tile.TaskTile
import nl.sbase.app.widget.SportWidgetReceiver
import nl.sbase.app.widget.TodoWidgetReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
class ManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val android = "http://schemas.android.com/apk/res/android"

    @Test fun `both widgets are there and closed to other apps`() {
        for (receiver in listOf(TodoWidgetReceiver::class.java, SportWidgetReceiver::class.java)) {
            val info = context.packageManager.getReceiverInfo(ComponentName(context, receiver), PackageManager.GET_META_DATA)
            assertFalse(info.exported)
            val update = Intent("android.appwidget.action.APPWIDGET_UPDATE").setPackage(context.packageName)
            assertTrue(context.packageManager.queryBroadcastReceivers(update, 0).any { it.activityInfo.name == receiver.name })
            val xml = info.loadXmlMetaData(context.packageManager, "android.appwidget.provider")
            while (xml.eventType != XmlPullParser.START_TAG) xml.next()
            for (name in listOf("previewImage", "description", "initialLayout")) {
                assertNotNull(context.getString(xml.getAttributeResourceValue(android, name, 0)))
            }
            assertEquals(AppWidgetProviderInfo.RESIZE_BOTH, xml.getAttributeIntValue(android, "resizeMode", 0))
        }
    }

    @Test fun `only the system can bind the tile`() {
        val info = context.packageManager.getServiceInfo(ComponentName(context, TaskTile::class.java), 0)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", info.permission)
        assertEquals("Nieuwe taak", info.loadLabel(context.packageManager))
    }

    @Test fun `links into the app cannot be changed by others`() {
        val intent = openIntent(context, "/todo?add=1")
        assertTrue(intent.isImmutable)
        val saved = shadowOf(intent).savedIntent
        assertEquals("sbase://open/todo?add=1" to MainActivity::class.java.name, saved.dataString to saved.component?.className)
    }
}
