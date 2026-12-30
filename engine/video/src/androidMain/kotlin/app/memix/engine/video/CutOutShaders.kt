package app.memix.engine.video

import app.memix.core.model.project.CutOutVideoCatalog

/** The shaders of [CutOutEffect]: the person alone (P4-13), and the person with a body effect around them (L-54). Both cut the person with the same lines. */
internal object CutOutShaders {
    const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""

    // Everything but the picture is sampled in the mask's own orientation (its first row is the picture's top, a texture's first row is its bottom): upside down.
    // uRamp = (half ramp, edge shift, one mask pixel, field range), the first three as shares of the shorter side; the guided step is CutOutField.guidedShiftShare.
    private val HEADER = """
precision highp float;
uniform sampler2D uTexSampler;
uniform sampler2D uFieldSampler;
uniform sampler2D uStrokeSampler;
uniform float uMaskOn;
uniform float uStrokesOn;
uniform float uGuided;
uniform float uGuideShift;
uniform vec4 uRamp;
uniform vec2 uTexel;
varying vec2 vTexSamplingCoord;

float texelsAt(vec2 maskUv) {
  return (texture2D(uFieldSampler, maskUv).r * 2.0 - 1.0) * uRamp.w;
}

float guidedShift(vec2 maskUv, float texels, vec3 here) {
  float gx = texelsAt(maskUv + vec2(uTexel.x, 0.0)) - texelsAt(maskUv - vec2(uTexel.x, 0.0));
  float gy = texelsAt(maskUv + vec2(0.0, uTexel.y)) - texelsAt(maskUv - vec2(0.0, uTexel.y));
  float len = length(vec2(gx, gy));
  if (len < 0.01) return 0.0;
  // The gradient points into the person, in the mask's axes (y down); the picture's y is up.
  vec2 toward = vec2(gx, -gy) / len * uTexel * ${CutOutVideoCatalog.GUIDE_REACH_TEXELS};
  vec3 inside = texture2D(uTexSampler, vTexSamplingCoord + toward).rgb;
  vec3 outside = texture2D(uTexSampler, vTexSamplingCoord - toward).rgb;
  vec3 spread = inside - outside;
  float span = dot(spread, spread);
  float like = span <= 0.0 ? 0.5 : clamp(dot(here - outside, spread) / span, 0.0, 1.0);
  float trust = smoothstep(${CutOutVideoCatalog.GUIDE_SPAN_FROM}, ${CutOutVideoCatalog.GUIDE_SPAN_TO}, span);
  float near = 1.0 - smoothstep(${CutOutVideoCatalog.GUIDE_BAND_FROM_TEXELS}, ${CutOutVideoCatalog.GUIDE_BAND_TO_TEXELS}, abs(texels));
  return (like * 2.0 - 1.0) * trust * near * uGuideShift;
}

float keptAt(vec2 uv, vec3 here, float guided) {
  vec2 maskUv = vec2(uv.x, 1.0 - uv.y);
  float texels = texelsAt(maskUv);
  float shifted = texels * uRamp.z + uRamp.y;
  if (guided > 0.5 && uGuideShift > 0.0 && abs(texels) < ${CutOutVideoCatalog.GUIDE_BAND_TO_TEXELS}) shifted += guidedShift(maskUv, texels, here);
  float t = clamp((shifted + uRamp.x) / (2.0 * uRamp.x), 0.0, 1.0);
  float kept = t * t * (3.0 - 2.0 * t);
  if (uStrokesOn > 0.5) {
    vec4 stroke = texture2D(uStrokeSampler, maskUv);
    float forced = stroke.a > 0.0 ? stroke.r / stroke.a : 0.0;
    kept = mix(kept, forced, stroke.a);
  }
  return kept;
}
"""

    /** The person alone, on nothing. */
    val CUT_OUT = HEADER + """
void main() {
  vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
  gl_FragColor = vec4(src.rgb, src.a * mix(1.0, keptAt(vTexSamplingCoord, src.rgb, uGuided), uMaskOn));
}
"""

    /**
     * The person with a body effect around them (L-54, [app.memix.core.model.project.BodyShape]), over their background when uBack.x is 1. The light's text is the shared one.
     * uField = (far slope of the field, lift of a flame's look-up); uUnits = the picture in shares of its shorter side; uBack = (background kept, gray, dark, seconds).
     */
    val BODY = HEADER + SharedKernels.bodies.getValue("light").substringBefore("kernel vec4") + """
uniform vec2 uField;
uniform vec2 uUnits;
uniform vec4 uLine;
uniform vec4 uGlow;
uniform vec3 uTint;
uniform vec4 uCopies;
uniform vec4 uBack;

float outsideAt(vec2 uv) {
  float v = texture2D(uFieldSampler, vec2(uv.x, 1.0 - uv.y)).r * 2.0 - 1.0;
  return -(v * uRamp.w + sign(v) * max(abs(v) - 0.5, 0.0) * uField.x) * uRamp.z - uRamp.y;
}

vec4 copyAt(float side, float cover) {
  vec2 uv = vTexSamplingCoord - vec2(side * uCopies.x / uUnits.x, 0.0);
  float a = keptAt(uv, vec3(0.0), 0.0) * cover * step(0.0, uv.x) * step(uv.x, 1.0);
  return vec4(mix(texture2D(uTexSampler, uv).rgb, uTint, uCopies.w) * a, a);
}

vec4 over(vec4 front, vec4 back) { return front + (1.0 - front.a) * back; }

void main() {
  vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
  float kept = keptAt(vTexSamplingCoord, src.rgb, uGuided);
  vec4 around;
  if (uCopies.x > 0.0) {
    around = over(over(copyAt(1.0, uCopies.y), copyAt(-1.0, uCopies.y)), over(copyAt(2.0, uCopies.z), copyAt(-2.0, uCopies.z)));
  } else {
    float below = outsideAt(vTexSamplingCoord - vec2(0.0, uField.y / uUnits.y));
    around = lightAround(outsideAt(vTexSamplingCoord), below, vTexSamplingCoord * uUnits, uLine, uGlow, uTint, uBack.w);
  }
  vec3 behind = mix(src.rgb, vec3(dot(src.rgb, vec3(0.2126, 0.7152, 0.0722))), uBack.y) * (1.0 - uBack.z);
  vec4 all = over(vec4(src.rgb * kept, kept), over(around, vec4(behind, 1.0) * uBack.x));
  gl_FragColor = vec4(all.rgb / max(all.a, 0.0001), src.a * all.a);
}
"""
}
