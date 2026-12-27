package app.memix.core.model.project

import kotlinx.serialization.Serializable

/** A look the user brought in from a `.cube` file (L-21). A [FilterRef] names it by [id], like a built-in filter. */
@Serializable
data class ImportedLook(val id: String, val name: String) {
    companion object {
        const val ID_PREFIX = "cube:"
    }
}
