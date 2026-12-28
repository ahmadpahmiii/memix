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
 * Google's picture search as Memix shows it (L-35): only Google's own pages, always with SafeSearch on. Every other site opens in the phone's browser, so
 * Memix never becomes a web browser of its own (the stores rate those for adults). One object per open page: it remembers the last address it corrected.
 */
class PictureSearchPage {
    private var corrected: String? = null

    fun stepTo(url: String): WebStep {
        val (scheme, authority, path, query) = ADDRESS.matchEntire(url)?.destructured ?: return WebStep.Ignore
        // "https://www.google.com@example.com" is example.com.
        val host = authority.substringAfterLast('@').substringBefore(':').lowercase()
        if (!scheme.equals("https", ignoreCase = true) || !GOOGLE.matches(host)) return WebStep.Leave(url)
        val parts = query.split('&')
        if (path != SEARCH_PATH || SAFE_SEARCH in parts) return WebStep.Stay
        val safe = "https://$host$path?" + (parts.filterNot { it.isEmpty() || it.startsWith("safe=") } + SAFE_SEARCH).joinToString("&")
        // Google sent it back without the setting: going there again would never end.
        if (safe == corrected) return WebStep.Stay
        corrected = safe
        return WebStep.Go(safe)
    }

    companion object {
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

private val ADDRESS = Regex("(https?)://([^/?#\\\\]+)([^?#]*)\\??([^#]*).*", RegexOption.IGNORE_CASE)
private val GOOGLE = Regex("(www\\.|images\\.|consent\\.)?google\\.(com|[a-z]{2}|com?\\.[a-z]{2})")
private const val SEARCH_PATH = "/search"
private const val SAFE_SEARCH = "safe=active"
private const val HEX = 16
