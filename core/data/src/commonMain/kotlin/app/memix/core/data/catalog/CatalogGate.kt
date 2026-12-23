package app.memix.core.data.catalog

import app.memix.core.data.supabase.SupabaseClientSource
import app.memix.core.domain.Logger
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.io.IOException

private const val HTTP_TOO_MANY_REQUESTS = 429
private const val FIRST_SERVER_ERROR = 500

/**
 * Turns "no network" in all its forms into one [CatalogUnreachableException] that a repository maps to Offline; shared by
 * the sound and template remotes. Everything else (a bad response, a client error) passes through and is reported as unexpected.
 */
internal class CatalogGate(private val source: SupabaseClientSource, private val logger: Logger, private val tag: String) {
    private var loggedIncompleteConfig = false

    val isConfigured: Boolean get() = source.isConfigured

    suspend fun <T> reachable(call: suspend () -> T): T {
        if (!source.isConfigured) {
            if (!loggedIncompleteConfig) {
                loggedIncompleteConfig = true
                logger.debug(tag, "No usable Supabase settings in this build (memix.supabase.* in local.properties): serving the saved catalog only")
            }
            throw CatalogUnreachableException("This build has no Supabase settings.")
        }
        return try {
            call()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestException) {
            throw CatalogUnreachableException("Catalog request failed", e)
        } catch (e: HttpRequestTimeoutException) {
            throw CatalogUnreachableException("Catalog request timed out", e)
        } catch (e: IOException) {
            throw CatalogUnreachableException("Catalog request failed", e)
        } catch (e: RestException) {
            // A paused free-plan project, an overloaded server or rate limiting: the catalog is not there right now.
            // Other 4xx answers are our own mistakes and stay unexpected.
            if (e.statusCode >= FIRST_SERVER_ERROR || e.statusCode == HTTP_TOO_MANY_REQUESTS) {
                throw CatalogUnreachableException("Catalog answered ${e.statusCode}", e)
            }
            throw e
        }
    }
}
