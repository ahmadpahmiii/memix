package app.memix.debug

// The sticker fixtures are a debug aid for the Android hand checks; an iOS debug build has none until P7.
internal actual suspend fun encodeFixtureFrame(pixels: IntArray, format: FixtureFormat): ByteArray? = null

internal actual suspend fun writeFixtureFile(relativePath: String, bytes: ByteArray): Boolean = false

internal actual suspend fun fixtureFileExists(relativePath: String): Boolean = false
