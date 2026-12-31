package app.memix.core.domain

import app.memix.core.domain.ads.InterstitialRules

/** Values the team changes without an app update (Firebase Remote Config). Implemented in :platform:services. */
interface AppConfig {
    /** Fetches and activates the latest values. On failure the cached or default values stay in use. */
    suspend fun refresh(): Outcome<Unit>

    /**
     * Base URL of catalog media (Supabase Storage until P6-07, then the R2 media domain), joined with each row's
     * `file_path` by [app.memix.core.domain.media.mediaUrl]. The Remote Config value `media_base_url`; when that is empty
     * a build-time fallback (docs/TECHNICAL_DESIGN.md); empty when neither is set.
     */
    val mediaBaseUrl: String

    /** The Supabase project URL of the sound catalog (P3-01), from the build; empty when the build has none. */
    val supabaseUrl: String

    /** The Supabase publishable key, the only key the app ships (docs/CREDENTIALS.md); empty when the build has none. */
    val supabasePublishableKey: String

    /** The client id Google's sign-in window needs (L-76), from the build. It is public. Empty when the build has none, and signing in then says it doesn't work yet. */
    val googleWebClientId: String

    /**
     * The privacy policy page (P5-01): the Remote Config value `privacy_policy_url`, else the build's `memix.privacy.policyUrl`;
     * empty until the owner has published one, and the About sheet then leaves the row out.
     */
    val privacyPolicyUrl: String

    /**
     * The key of the GIF service KLIPY (L-34): the Remote Config value `gif_search_key`; empty until the owner has the service's written permission, and the
     * Stickers sheet then has no GIFs tab. It reaches every phone, so it is not a secret (docs/CREDENTIALS.md).
     */
    val gifSearchKey: String

    /**
     * Whether captions can be read aloud with the phone's voices (L-57): the Remote Config value `read_aloud_enabled`, false until the owner has settled the terms of those voices for
     * videos people publish. The caption's tool bar has no Read aloud tool until then.
     */
    val isReadAloudOn: Boolean

    /** The editor tools to hide (P6-14): the Remote Config value `tools_off`, ids separated by commas ([SwitchableTool.id]); empty leaves it to the build's own list ([HiddenToolsUseCase]). */
    val toolsOff: String

    /** "1.0.0 (123)": the build's version name and code, for the About sheet. */
    val versionLabel: String

    /** The build's version code; [LOCAL_VERSION_CODE] for a build that never went to the store. */
    val versionCode: Long

    /** The lowest version code that may still be used (P6-17): the Remote Config value `min_version_android`; 0, so every version, when it is missing or not a number. */
    val minVersionCode: Long

    /** Memix's page in the store; empty while it has none (iOS). */
    val storePageUrl: String

    /** The build's AdMob rewarded and interstitial unit ids: Google's public test units in debug and benchmark builds (P5-02, P5-03). */
    val rewardedAdUnitId: String
    val interstitialAdUnitId: String

    /**
     * The interstitial's cap (P5-03): Remote Config `interstitial_enabled` (kill switch, default true) and `interstitial_every_n_exports`
     * (default 3, held to 3..20), read when asked, so a refresh takes effect on the next export. Without a fetched value the in-app default applies.
     */
    val interstitialRules: InterstitialRules

    companion object {
        /** What debug and benchmark builds have (androidApp/build.gradle.kts). */
        const val LOCAL_VERSION_CODE = 1L
    }
}
