package app.memix.platform.services

import app.memix.core.domain.drafts.AppFilePlaces

/** Application Support; the share sheet gives other apps their own copy, so a plain path will do. */
internal object IosFilePlaces : AppFilePlaces {
    override fun absolute(path: String): String = AppFileSystem.absolutePath(path)

    override fun forOthers(path: String): String = absolute(path)
}
