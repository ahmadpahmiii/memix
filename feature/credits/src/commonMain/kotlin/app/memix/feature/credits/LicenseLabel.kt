package app.memix.feature.credits

import androidx.compose.runtime.Composable
import memix.feature.credits.generated.resources.Res
import memix.feature.credits.generated.resources.credits_license_cc0
import memix.feature.credits.generated.resources.credits_license_cc_by
import memix.feature.credits.generated.resources.credits_license_licensed
import memix.feature.credits.generated.resources.credits_license_own
import memix.feature.credits.generated.resources.credits_license_royalty_free
import org.jetbrains.compose.resources.stringResource

/** The catalog's `license_type` code in words; a code this app doesn't know is shown as it is, so nothing is hidden. */
@Composable
internal fun licenseLabel(licenseType: String): String = when (licenseType) {
    "CC0" -> stringResource(Res.string.credits_license_cc0)
    "CC-BY" -> stringResource(Res.string.credits_license_cc_by)
    "royalty-free" -> stringResource(Res.string.credits_license_royalty_free)
    "own" -> stringResource(Res.string.credits_license_own)
    "licensed" -> stringResource(Res.string.credits_license_licensed)
    else -> licenseType
}
