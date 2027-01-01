#version 330

in vec2 local;
flat in vec2 extent;
flat in vec4 lightData;
flat in float cut;
flat in int shadowOnly;
out vec4 fragColor;

float band(float distanceToLine, float width, float aa) {
    return 1.0 - smoothstep(width-aa, width+aa, abs(distanceToLine));
}

// Coordinates are in design units, so the silhouette matches HudFrame.contains
// at each Minecraft GUI scale, including the narrow side sockets.
void main() {
    vec2 a = abs(local);
    vec2 border = extent - a;
    bool strip = extent.y < 30.0;
    float pin = strip ? 2.0 : 5.0;
    float slot = pin * (1.0-smoothstep(strip ? 2.0 : 5.0,strip ? 6.0 : 15.0,a.y));
    float shoulder = min(24.0,extent.x*.20);
    float recess = (strip ? 3.0 : 5.5) *
                    (1.0 - smoothstep(shoulder, shoulder + (strip ? 10.0 : 16.0),a.x));
    float bevel = (cut-border.x-border.y)*.707107;
    float d = max(max(slot-border.x,recess-border.y),bevel);
    float aa = max(.15,.55*fwidth(d));
    float coverage = 1.0-smoothstep(-aa,aa,d);
    if (shadowOnly != 0) {
        if (d < -aa) discard;
        float falloff = max(0.0,d) / (1.55+0.66*lightData.r);
        fragColor = vec4(.012,.016,.018,.30*(1.0-coverage)*exp2(-falloff*falloff)*lightData.a);
        return;
    }
    if (coverage <= 0.0) discard;
    float flags = floor(lightData.b*255.0+.5);
    float hot = mod(flags,128.0)/127.0;
    vec2 p = local + extent;
    vec2 delta = (p - lightData.rg*extent*2.0) / vec2(62.0,52.0);
    float pulse = hot * exp2(-dot(delta,delta));
    float shade = .5 - .5*local.y/extent.y;
    vec3 color = mix(vec3(.044,.052,.058),vec3(.10,.115,.119),shade);
    color += .014*pulse;
    float alpha = (flags >= 128.0) ? 1.0 : (strip ? .71 : .61);

    // One quiet hairline, with a soft falloff toward the inside of the panel.
    float rim = band(d+.48,.36,aa);
    float glow = exp2(-.20*d*d);
    color = mix(color,vec3(1.0),rim*(.28+.10*pulse) + glow*(.035+.025*pulse));
    fragColor = vec4(color,coverage*alpha*lightData.a);
}
