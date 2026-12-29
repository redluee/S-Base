package nl.sbase.momenten.core

import nl.sbase.momenten.data.ManualEntity
import nl.sbase.momenten.data.ManualState

/** "12 geüpload, 3 stonden er al". */
data class ManualSummary(
    val total: Int = 0,
    val pending: Int = 0,
    /** Pending files that may only go over Wi-Fi. */
    val pendingWifi: Int = 0,
    val sent: Int = 0,
    val existed: Int = 0,
    val failed: Int = 0,
) {
    companion object {
        fun of(items: List<ManualEntity>) = ManualSummary(
            total = items.size,
            pending = items.count { it.state == ManualState.PENDING },
            pendingWifi = items.count { it.state == ManualState.PENDING && !it.mobileOk },
            sent = items.count { it.state == ManualState.SENT },
            existed = items.count { it.state == ManualState.EXISTED },
            failed = items.count { it.state == ManualState.FAILED },
        )
    }
}
