package com.cardscan.app.domain

/**
 * Per-code cooldown tracker preventing duplicate scan inflation when a barcode is held
 * in view or two adjacent barcodes alternate rapidly in continuous scan mode.
 */
class ScanCooldownTracker(
    private val cooldownMs: Long = 3_500L,
    private val pruneWindowMs: Long = 60_000L,
    private val maxEntries: Int = 64,
) {
    private val recentScanTimes = LinkedHashMap<String, Long>()

    @Synchronized
    fun shouldAccept(code: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return false
        val lastTime = recentScanTimes[trimmed]
        if (lastTime != null && nowMs - lastTime <= cooldownMs) {
            return false
        }
        recentScanTimes[trimmed] = nowMs
        if (recentScanTimes.size > maxEntries) {
            recentScanTimes.entries.removeAll { nowMs - it.value > pruneWindowMs }
        }
        return true
    }

    @Synchronized
    fun trackedCount(): Int = recentScanTimes.size

    @Synchronized
    fun reset() {
        recentScanTimes.clear()
    }
}
