package app.memix

/**
 * What another app shared with Memix through the phone's share sheet (L-13): the items' addresses, in its order. [isOnePhoto]: exactly one
 * item and it is a photo, which can become either kind of meme, so the app asks; anything else starts a video meme.
 * Not a data class: sharing the same photo again is a new share.
 */
class SharedMedia(val uris: List<String>, val isOnePhoto: Boolean)
