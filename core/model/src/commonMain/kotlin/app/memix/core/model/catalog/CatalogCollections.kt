package app.memix.core.model.catalog

private const val COLLECTION_MARK = "_pick_"

/**
 * Whether a category id names a collection the owner put together (`sound_pick_*`, `template_photo_pick_*`, `template_video_pick_*`). Its items keep their own
 * category and carry the collection's id as a tag, so one item can be in several. It is a pick, not a chart: never show one under "Trending".
 */
fun isCollection(categoryId: String): Boolean = COLLECTION_MARK in categoryId
