package com.cardscan.app.domain

/**
 * Frame-presence and per-code cooldown tracker preventing duplicate scan inflation when:
 * 1) A barcode is held continuously in view (locked until absent for [absenceResetMs])
 * 2) Two adjacent barcodes alternate rapidly in continuous scan mode (per-code [cooldownMs])
 */
class ScanCooldownTracker(
    private val cooldownMs: Long = 3_500L,
    private val absenceResetMs: Long = 600L,
    private val pruneWindowMs: Long = 60_000L,
    private val maxEntries: Int = 64,
) {
    private val recentScanTimes = LinkedHashMap<String, Long>()
    private val presentCodesLastSeen = LinkedHashMap<String, Long>()

    /**
     * Evaluates all barcodes visible in the current camera frame (pass an empty set when no
     * barcode is detected in the frame so held codes unlock after leaving view).
     *
     * A code held continuously in view is accepted once and stays locked until it has been
     * absent from camera frames for at least [absenceResetMs]. Re-presenting a code after
     * absence is still subject to [cooldownMs] to prevent rapid ping-pong double counts.
     */
    @Synchronized
    fun onFrameObserved(
        visibleCodes: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<String> {
        val normalizedVisible = LinkedHashSet<String>(visibleCodes.size)
        for (raw in visibleCodes) {
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty()) {
                normalizedVisible.add(trimmed)
            }
        }

        // Unlock codes that have genuinely left the camera frame for at least absenceResetMs
        val iter = presentCodesLastSeen.entries.iterator()
        while (iter.hasNext()) {
            val (code, lastSeen) = iter.next()
            if (code !in normalizedVisible && nowMs - lastSeen >= absenceResetMs) {
                iter.remove()
            }
        }

        val accepted = mutableListOf<String>()
        for (code in normalizedVisible) {
            if (presentCodesLastSeen.containsKey(code)) {
                // Still held in view: refresh presence timestamp and keep locked
                presentCodesLastSeen[code] = nowMs
            } else {
                presentCodesLastSeen[code] = nowMs
                if (shouldAccept(code, nowMs)) {
                    accepted.add(code)
                }
            }
        }
        return accepted
    }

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
        presentCodesLastSeen.clear()
    }
}
