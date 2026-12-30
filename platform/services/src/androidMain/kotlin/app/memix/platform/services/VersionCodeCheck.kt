package app.memix.platform.services

/**
 * Hand-check hook for the forced update (P6-17). Debug and benchmark builds all have version code 1, which is never asked to update; with a pretended
 * code they follow Remote Config `min_version_android` like a build from Play. MainActivity arms it in those builds only (`--el memix.versionCode 2`).
 * Steps: docs/runbooks/force-update.md.
 */
object VersionCodeCheck {
    @Volatile internal var pretended: Long? = null
        private set

    fun arm(versionCode: Long) {
        pretended = versionCode
    }
}
