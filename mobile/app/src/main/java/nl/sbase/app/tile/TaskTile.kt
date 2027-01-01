package nl.sbase.app.tile

import android.annotation.SuppressLint
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import nl.sbase.app.openIntent
import nl.sbase.app.routeIntent

/** "Nieuwe taak" in the quick settings. */
class TaskTile : TileService() {
    override fun onStartListening() {
        qsTile?.run {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun(::openQuickAdd) else openQuickAdd()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openQuickAdd() {
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(openIntent(this, ROUTE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(routeIntent(this, ROUTE))
    }

    private companion object {
        const val ROUTE = "/todo?add=1"
    }
}
