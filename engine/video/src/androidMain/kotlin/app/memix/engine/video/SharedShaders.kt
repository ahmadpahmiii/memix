package app.memix.engine.video

/**
 * The effects and transitions of L-47 on Android. Their text is written once, for Core Image (`engine/video/kernels/shared_*.cikernel`), whose language is GL's with a few words
 * of its own; the lines here give those words their GL meaning, so both phones draw with the same text and can't drift apart. Core Image counts rows from the bottom,
 * as GL's texture coordinates do, so the text's own flip holds here too.
 */
internal object SharedShaders {
    private const val WORDS = """
uniform vec2 uSize;
#define kernel
#define sampler sampler2D
#define destCoord() (vTexSamplingCoord * uSize)
#define samplerTransform(image, place) ((place) / uSize)
#define sample(image, place) texture2D(image, place)
"""

    /** The fragment shader of the effect text [name] (`SharedEffects.drawnBy`), or null when there is none. Its numbers are `uNumbersA` and `uNumbersB`. */
    fun effect(name: String): String? {
        val text = SharedKernels.effects[name] ?: return null
        return EffectShaders.HEADER + WORDS + text + """
uniform vec4 uNumbersA;
uniform vec4 uNumbersB;
void main() { gl_FragColor = vec4(${kernelNameOf(text)}(uTexSampler, uSize, uNumbersA, uNumbersB).rgb, 1.0); }
"""
    }

    /**
     * The fragment shader of transition [id], or null when there is none. Android draws a transition as two layers that never see each other ([TransitionShaders]), so the
     * text's own last step, which mixes both pictures, is left out and this one draws one layer: its picture, read [taps] times along a smear, with the share of it that shows.
     */
    fun transition(id: String, taps: Int): String? {
        val text = SharedKernels.transitions[id] ?: return null
        val spread = if (taps == 1) "0.0" else "(2.0 * float(i) - ${taps - 1}.0) / ${taps - 1}.0"
        return EffectShaders.HEADER + WORDS + "uniform vec4 uState;\n" + text.substringBefore("kernel vec4") + """
void main() {
  vec2 px = vec2(vTexSamplingCoord.x, 1.0 - vTexSamplingCoord.y) * uSize;
  float side = uState.x;
  vec3 c = vec3(0.0);
  float seen = 0.0;
  for (int i = 0; i < $taps; i++) {
    vec2 at = placeAt(px, uSize, uState.zw, side, $spread);
    seen = inside(at, uSize);
    c += texture2D(uTexSampler, vec2(at.x, uSize.y - at.y) / uSize).rgb * seen;
  }
  c = mix(c / $taps.0, vec3(seen), lightAt(px, uSize, uState.zw));
  float m = weightAt(px, uSize, uState.zw);
  gl_FragColor = vec4(c, mix(1.0, mix(1.0 - m, m, side), uState.y));
}
"""
    }

    /** The fragment shader of one eye turned to the camera (L-68). */
    val EYE_CONTACT: String = EffectShaders.HEADER + WORDS + SharedKernels.bodies.getValue("eyes") + """
uniform vec4 uCorners;
uniform vec4 uLids;
uniform vec4 uLook;
void main() { gl_FragColor = memixEyeContact(uTexSampler, uSize, uCorners, uLids, uLook); }
"""

    private fun kernelNameOf(text: String): String = text.substringAfter("kernel vec4 ").substringBefore('(')
}
