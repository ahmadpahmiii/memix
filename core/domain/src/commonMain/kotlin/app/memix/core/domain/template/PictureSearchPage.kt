package app.memix.core.domain.template

/** Where a tap on the picture search's page leads (spec docs/ux/specs/L-35-browse-memes.md). */
sealed interface WebStep {
    /** The page goes there itself. */
    data object Stay : WebStep

    /** The page goes to [url] in its place. */
    data class Go(val url: String) : WebStep

    /** Another site: it opens in the phone's browser. */
    data class Leave(val url: String) : WebStep

    /** Another app's address, or none at all: nothing happens. */
    data object Ignore : WebStep
}

/**
 * Google's picture search as Memix shows it (L-35): only Google's own search pages, with SafeSearch on. Every other page opens in the phone's browser, so Memix
 * never becomes a web browser of its own (the stores rate those for adults). One object per open page: it remembers what it corrected.
 */
class PictureSearchPage {
    private var corrections = 0
    private var filteredWords: String? = null

    /** The page wants to go to [url]. */
    fun stepTo(url: String): WebStep {
        val address = WebAddress.of(url) ?: return WebStep.Ignore
        return if (address.isSearchPage) address.withSafeSearch(url) else WebStep.Leave(url)
    }

    /**
     * The page is at [url], however it got there: a form or the page's own code goes places without asking first. [isSamePage] when only the address changed.
     * Answer a [WebStep.Go] with [replaceWith], so that going back doesn't end at the uncorrected address again.
     */
    fun arrivedAt(url: String, isSamePage: Boolean): WebStep {
        val address = WebAddress.of(url) ?: return WebStep.Ignore
        if (!address.isGoogle) return WebStep.Leave(url)
        if (address.path == SEARCH_PATH && address.isSafe) {
            filteredWords = address.words
            corrections = 0
        }
        // Opening a picture may drop the setting from the address; the list behind it is still the filtered one.
        if (isSamePage && address.words != null && address.words == filteredWords) return WebStep.Stay
        return address.withSafeSearch(url)
    }

    private fun WebAddress.withSafeSearch(url: String): WebStep {
        if (path != SEARCH_PATH || isSafe) return WebStep.Stay
        // Google keeps dropping the setting: correcting it forever would never show a page.
        if (corrections == MAX_CORRECTIONS) return WebStep.Leave(url)
        corrections++
        return WebStep.Go("https://$host$path?" + (settings.filterNot { it.startsWith("safe=") } + SAFE_SEARCH).joinToString("&") + place)
    }

    companion object {
        /** The script that puts [url] in the place of the page that is open. */
        fun replaceWith(url: String): String = "location.replace(\"${url.replace("\\", "%5C").replace("\"", "%22")}\")"

        /** The address of the pictures for [words], as meme templates. */
        fun addressFor(words: String): String {
            val typed = words.trim().take(MAX_QUERY_LENGTH)
            val whole = if (typed.contains("meme", ignoreCase = true)) typed else "$typed meme template"
            return "https://www.google.com$SEARCH_PATH?tbm=isch&$SAFE_SEARCH&q=" + whole.encodeToByteArray().joinToString("") { byte ->
                val char = byte.toInt().toChar()
                if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9') char.toString() else "%" + byte.toUByte().toString(HEX).padStart(2, '0').uppercase()
            }
        }

        /**
         * Runs in the page and answers with the browser's name, a line break and the address of the picture that is open, or with nothing when none is. The open
         * picture is the one that is most of the page wide, or that comes from the site itself: the small ones in the list are Google's own copies.
         *
         * shortcut: it reads how Google shows a picture today; when Google changes that, a new rule here needs an app update.
         */
        const val FIND_OPEN_PICTURE = """
            (function () {
              var pageWidth = window.innerWidth, pageHeight = window.innerHeight, best = null;
              Array.prototype.forEach.call(document.images, function (image) {
                var box = image.getBoundingClientRect(), address = image.currentSrc || image.src;
                var seenWidth = Math.min(box.right, pageWidth) - Math.max(box.left, 0), seenHeight = Math.min(box.bottom, pageHeight) - Math.max(box.top, 0);
                if (!image.naturalWidth || Math.min(box.width, box.height) < 100 || seenWidth < box.width / 2 || seenHeight < box.height / 2) return;
                if (!/^(https:|data:image\/)/.test(address)) return;
                var fromSite = /^https:/.test(address) && !/^https:\/\/([^\/]+\.)?(google|gstatic)\.[^\/]+\//.test(address);
                if (box.width < pageWidth * 0.6 && !(fromSite && Math.max(image.naturalWidth, image.naturalHeight) >= 300)) return;
                var size = image.naturalWidth * image.naturalHeight;
                if (!best || size > best.size) best = { size: size, address: address };
              });
              return best ? navigator.userAgent + '\n' + best.address : '';
            })()
        """
    }
}

/** The parts of a web address that the rules look at. [place] is what follows the "#", with it. */
private class WebAddress(private val isEncrypted: Boolean, val host: String, val path: String, val settings: List<String>, val place: String) {
    val isGoogle get() = isEncrypted && GOOGLE.matches(host)
    val isSearchPage get() = isGoogle && (host.startsWith("consent.") || path in SEARCH_PAGES || path.startsWith("/sorry/"))
    val isSafe get() = settings.filter { it.startsWith("safe=") } == listOf(SAFE_SEARCH)
    val words get() = settings.firstOrNull { it.startsWith("q=") }?.replace("%20", "+")?.lowercase()

    companion object {
        /** Null for anything but a web address. */
        fun of(url: String): WebAddress? {
            val (scheme, authority, path, query, place) = ADDRESS.matchEntire(url)?.destructured ?: return null
            // "https://www.google.com@example.com" is example.com.
            val host = authority.substringAfterLast('@').substringBefore(':').lowercase()
            return WebAddress(scheme.equals("https", ignoreCase = true), host, path.ifEmpty { "/" }, query.split('&').filter { it.isNotEmpty() }, place)
        }
    }
}

private val ADDRESS = Regex("(https?)://([^/?#\\\\]+)([^?#]*)\\??([^#]*)(.*)", RegexOption.IGNORE_CASE)

/** Google's main address and those of the countries and languages Memix is made for; www.google.com answers in every country. */
private val GOOGLE = Regex("(www\\.|images\\.|consent\\.)?google\\.(com|co\\.id|co\\.in|com\\.br|com\\.mx|es|pt)")
private const val SEARCH_PATH = "/search"

/** The search, its start pages, the picture page and the way out to a site. Maps, mail and pages of other sites on Google's address are left out. */
private val SEARCH_PAGES = setOf("/", SEARCH_PATH, "/imghp", "/webhp", "/images", "/imgres", "/url")
private const val SAFE_SEARCH = "safe=active"

/** More than anyone taps before one page has loaded. */
private const val MAX_CORRECTIONS = 5
private const val HEX = 16
