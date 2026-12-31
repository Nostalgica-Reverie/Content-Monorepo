layout(std430, binding = 0) readonly buffer Meshes {
    vec4 meshes[];
};

struct Part {
    vec4 x, y, z, tint;
    vec2 light;
    int flags, place;
};

layout(std430, binding = 1) readonly buffer Parts {
    Part parts[];
};

const int CORNERS[6] = int[](0, 1, 2, 2, 3, 0);

Part part;

const int LIGHTING = 1, LIGHT0 = 2, LIGHT1 = 4, COLOR_MATERIAL = 8, NORMALIZE = 16, RESCALE = 32;

bool has(int flag) {
    return (part.flags & flag) != 0;
}

vec3 turnedNormal(vec3 normal) {
    vec3 a = vec3(part.x.x, part.y.x, part.z.x), b = vec3(part.x.y, part.y.y, part.z.y), c = vec3(part.x.z, part.y.z, part.z.z);
    vec3 bc = cross(b, c), ca = cross(c, a), ab = cross(a, b);
    float determinant = dot(a, bc);
    vec3 turned = bc * normal.x + ca * normal.y + ab * normal.z;
    if (has(NORMALIZE)) return determinant == 0.0 ? turned : normalize(turned) * sign(determinant);
    if (has(RESCALE)) return turned * sign(determinant) / length(ab);
    return determinant == 0.0 ? vec3(0.0) : turned / determinant;
}

vec3 lit(int light, vec3 eye, vec3 turned, vec3 ambient, vec3 diffuse) {
    vec4 at = gl_LightSource[light].position;
    vec3 direction = normalize(at.xyz - eye * at.w);
    return ambient * gl_LightSource[light].ambient.rgb + diffuse * gl_LightSource[light].diffuse.rgb * max(dot(turned, direction), 0.0);
}

void main() {
    part = parts[gl_VertexID / 36];
    int corner = gl_VertexID % 36;
    int at = (part.place + corner / 6 * 4 + CORNERS[corner % 6]) * 2;
    vec4 first = meshes[at], second = meshes[at + 1];
    vec4 local = vec4(first.xyz, 1.0);
    vec4 eye = vec4(dot(part.x, local), dot(part.y, local), dot(part.z, local), 1.0);
    gl_Position = gl_ProjectionMatrix * eye;
    gl_ClipVertex = eye;
    gl_FogFragCoord = RADIAL_FOG ? length(eye.xyz) : abs(eye.z);
    gl_TexCoord[0] = gl_TextureMatrix[0] * vec4(first.w, second.x, 0.0, 1.0);
    gl_TexCoord[1] = gl_TextureMatrix[1] * vec4(part.light, 0.0, 1.0);
    gl_TexCoord[2] = gl_TextureMatrix[2] * gl_MultiTexCoord2;
    gl_FrontSecondaryColor = vec4(0.0);
    gl_FrontColor = part.tint;
    if (!has(LIGHTING)) return;
    vec3 ambient = has(COLOR_MATERIAL) ? part.tint.rgb : gl_FrontMaterial.ambient.rgb;
    vec4 diffuse = has(COLOR_MATERIAL) ? part.tint : gl_FrontMaterial.diffuse;
    vec3 turned = turnedNormal(second.yzw);
    vec3 color = gl_FrontMaterial.emission.rgb + ambient * gl_LightModel.ambient.rgb;
    if (has(LIGHT0)) color += lit(0, eye.xyz, turned, ambient, diffuse.rgb);
    if (has(LIGHT1)) color += lit(1, eye.xyz, turned, ambient, diffuse.rgb);
    gl_FrontColor = vec4(color, diffuse.a);
}
