package app.memix.debug

/** The picture formats a fixture frame can be encoded as. */
internal enum class FixtureFormat { PNG, WEBP_LOSSLESS }

/** One 96 x 96 fixture frame (ARGB) as a whole PNG or still WebP file, or null where the platform can't encode (iOS until P7). */
internal expect suspend fun encodeFixtureFrame(pixels: IntArray, format: FixtureFormat): ByteArray?

/** Writes [bytes] to [relativePath] under the app's files folder if no file is there yet; true when the file exists after the call. */
internal expect suspend fun writeFixtureFile(relativePath: String, bytes: ByteArray): Boolean

/** Whether the app's files folder holds [relativePath]. */
internal expect suspend fun fixtureFileExists(relativePath: String): Boolean
