#version 330

uniform sampler2D InSampler;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 pixel = 1.0 / vec2(textureSize(InSampler, 0));
#if FILTER_STEP == 0
    // Four bilinear samples cover the original 4 x 4 texels.
    vec3 sum = texture(InSampler,texCoord-pixel).rgb + texture(InSampler,texCoord+pixel).rgb
             + texture(InSampler,texCoord-vec2(pixel.x,-pixel.y)).rgb
             + texture(InSampler,texCoord+vec2(pixel.x,-pixel.y)).rgb;
    fragColor = vec4(sum*.25, 1.0);
#elif FILTER_STEP == 3
    // Equivalent to a 57% black overlay, applied to the scene alone.
    fragColor = vec4(texture(InSampler,texCoord).rgb * .43, 1.0);
#else
    // Pair the eight non-central Gaussian taps with linear sampling.
    float spread = clamp(float(textureSize(InSampler,0).y)/270.0, .8, 2.0);
#if FILTER_STEP == 1
    vec2 stepUV = vec2(spread*pixel.x, 0.0);
#else
    vec2 stepUV = vec2(0.0, spread*pixel.y);
#endif
    vec3 result = texture(InSampler,texCoord).rgb * .227027027;
    result += .316216216 * (texture(InSampler,texCoord+stepUV*1.38461538).rgb
                         + texture(InSampler,texCoord-stepUV*1.38461538).rgb);
    result += .070270270 * (texture(InSampler,texCoord+stepUV*3.23076923).rgb
                         + texture(InSampler,texCoord-stepUV*3.23076923).rgb);
    fragColor = vec4(result, 1.0);
#endif
}
