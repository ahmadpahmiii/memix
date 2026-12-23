package app.memix.core.domain.ads

/** What the phone remembers about shown interstitials, next to `ExportPreferences.finishedExportCount`. Main-safe: disk work happens off the main thread. */
interface InterstitialHistory {
    /** The finished-export count when an interstitial last showed; 0 when none ever has. */
    suspend fun lastShownAtExport(): Int

    suspend fun markShownAt(finishedExports: Int)

    /** Forgets every shown ad (the debug counter reset). */
    suspend fun clear()
}
