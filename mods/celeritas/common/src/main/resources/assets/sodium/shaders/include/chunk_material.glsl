const uint MATERIAL_USE_MIP_OFFSET = 0u;
const uint MATERIAL_ALPHA_CUTOFF_OFFSET = 1u;

// Indexed by the ordinal of AlphaCutoffParameter. A vec4 because some GLSL 1.30 compilers reject const arrays.
const vec4 ALPHA_CUTOFF = vec4(0.0, 0.01, 0.1, 0.5);

float _material_mip_bias(uint material) {
    return ((material >> MATERIAL_USE_MIP_OFFSET) & 1u) != 0u ? 0.0 : -4.0;
}

float _material_alpha_cutoff(uint material) {
    return ALPHA_CUTOFF[(material >> MATERIAL_ALPHA_CUTOFF_OFFSET) & 3u];
}