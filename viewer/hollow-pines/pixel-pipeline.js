/**
 * HOLLOW PINES — one beauty/depth render and one pixel-art composite.
 * Original composition code. Three.js r180's neutral tone mapping and transfer
 * functions are used through its MIT-licensed shader chunks.
 *
 * This is a perspective 3D scene, not a sprite or pre-rendered background.
 * The scene is rasterised once on a fixed integer CSS pixel grid. Perceptual
 * luminance bands preserve material hue; view-space depth creates a restrained
 * one-pixel silhouette. There is no noise, time-varying dither or RGB posteriser.
 */
import * as THREE from 'three';
import { FullScreenQuad } from 'three/addons/postprocessing/Pass.js';

const vertexShader = /* glsl */`
 varying vec2 vUv;
 void main() {
   vUv = uv;
   gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
 }
`;

const fragmentShader = /* glsl */`
 #include <tonemapping_pars_fragment>
 // ShaderMaterial's r180 WebGL prefix supplies sRGBTransferOETF.
 uniform sampler2D tDiffuse;
 uniform sampler2D tDepth;
 uniform vec2 texel;
 uniform float cameraNear;
 uniform float cameraFar;
 uniform float cameraTanHalfFov;
 uniform float daylight;
 uniform float shadowHuePreservation;
 uniform float hurt;
 uniform float vignette;
 uniform float pixelStyle;
 varying vec2 vUv;

 float viewDistance(vec2 uv) {
   float z = texture2D(tDepth, clamp(uv, texel * .5, vec2(1.) - texel * .5)).x;
   return cameraNear * cameraFar / (cameraFar - z * (cameraFar - cameraNear));
 }

 void main() {
   vec3 hdr = max(vec3(0.), texture2D(tDiffuse, vUv).rgb);
   // Retain Neutral's highlight roll-off and target luminance. Its subtractive
   // black offset otherwise oversaturates dark foliage by nearly removing the
   // weakest colour channel. In daylight shade, preserve the incoming colour
   // ratios instead; nighttime light levels and grading remain unchanged.
   const vec3 luma = vec3(.2126, .7152, .0722);
   vec3 mapped = NeutralToneMapping(hdr);
   float sourceY = max(dot(hdr, luma), .00001);
   float mappedY = dot(mapped, luma);
   vec3 stableHue = hdr * (mappedY / sourceY);
   float preserve = (1. - smoothstep(.04, .24, sourceY)) * daylight * .8 * shadowHuePreservation;
   mapped = mix(mapped, stableHue, preserve);
   vec3 c = sRGBTransferOETF(vec4(mapped, 1.)).rgb;
   float y = dot(c, vec3(.2126, .7152, .0722));

   if (pixelStyle > .5) {
     // Warm light is in the directional light, not an orange screen overlay.
     // Only the darkest daylight colours receive a small cool chromatic lift.
     float shadow = (1. - smoothstep(.12, .48, y)) * daylight;
     c *= mix(vec3(1.), vec3(.95, 1.005, 1.065), shadow * .5);
     y = max(.0001, dot(c, vec3(.2126, .7152, .0722)));

     // Fourteen display-lightness steps, with finer spacing near black.
     // Scale all channels together: hue relationships survive the stylisation.
     float perceptual = sqrt(clamp(y, 0., 1.));
     float band = floor(perceptual * 14. + .5) / 14.;
     float stepped = band * band;
     c *= mix(1., stepped / y, .88);

     float d = viewDistance(vUv);
     float left = viewDistance(vUv - vec2(texel.x, 0.));
     float right = viewDistance(vUv + vec2(texel.x, 0.));
     float up = viewDistance(vUv + vec2(0., texel.y));
     float down = viewDistance(vUv - vec2(0., texel.y));
     // The threshold is in metres and grows with the projected pixel size.
     // Ordinary smooth terrain gradients are not turned into contour noise.
     float pixelWorld = 2. * d * cameraTanHalfFov * texel.y;
     float threshold = max(.16, pixelWorld * 2.15);
     float gap = max(max(left - d, right - d), max(up - d, down - d));
     float silhouette = smoothstep(threshold, threshold * 3., gap);
     silhouette *= 1. - step(cameraFar * .96, d);
     // Dark branches already have a readable silhouette. Avoid doubling their
     // black edge, while retaining a thin outline on lit props and the player.
     silhouette *= mix(.42, 1., smoothstep(.08, .38, y));
     c *= vec3(1.) - silhouette * vec3(.16, .14, .10);
   }

   float edge = smoothstep(.28, .76, length((vUv - .5) * vec2(1.04, 1.)));
   c *= 1. - vignette * edge;
   c = mix(c, vec3(c.r * .88 + .10, c.g * .64, c.b * .63), hurt * edge * .22);
   gl_FragColor = vec4(clamp(c, 0., 1.), 1.);
 }
`;

export class PixelPipeline {
 constructor(renderer, scene, camera) {
   this.renderer = renderer;
   this.scene = scene;
   this.camera = camera;
   this.target = new THREE.WebGLRenderTarget(1, 1, {
     type: THREE.HalfFloatType,
     minFilter: THREE.NearestFilter,
     magFilter: THREE.NearestFilter,
     depthBuffer: true,
     stencilBuffer: true,
     generateMipmaps: false,
   });
   this.target.texture.name = 'Hollow Pines linear beauty';
   this.target.texture.colorSpace = THREE.LinearSRGBColorSpace;
   // A packed depth/stencil attachment lets the same beauty pass isolate the
   // local survivor's visible opaque pixels without a second scene pass.
   this.target.depthTexture = new THREE.DepthTexture(1, 1, THREE.UnsignedInt248Type);
   this.target.depthTexture.format = THREE.DepthStencilFormat;
   this.target.depthTexture.name = 'Hollow Pines view depth';
   this.target.depthTexture.minFilter = this.target.depthTexture.magFilter = THREE.NearestFilter;
   this.uniforms = {
     tDiffuse: { value: this.target.texture },
     tDepth: { value: this.target.depthTexture },
     texel: { value: new THREE.Vector2(1, 1) },
     cameraNear: { value: camera.near },
     cameraFar: { value: camera.far },
     cameraTanHalfFov: { value: Math.tan(THREE.MathUtils.degToRad(camera.fov) * .5) },
     toneMappingExposure: { value: .98 },
     daylight: { value: 1 },
     shadowHuePreservation: { value: 1 },
     hurt: { value: 0 },
     vignette: { value: .035 },
     pixelStyle: { value: 1 },
     time: { value: 0 },
   };
   this.material = new THREE.ShaderMaterial({
     name: 'Hollow Pines pixel lightness and silhouette',
     uniforms: this.uniforms,
     vertexShader,
     fragmentShader,
     depthTest: false,
     depthWrite: false,
     toneMapped: false,
   });
   this.quad = new FullScreenQuad(this.material);
 }

 setSize(width, height) {
   this.target.setSize(width, height);
   this.uniforms.texel.value.set(1 / width, 1 / height);
   this.width = width;
   this.height = height;
 }

 render() {
   const r = this.renderer;
   this.uniforms.cameraNear.value = this.camera.near;
   this.uniforms.cameraFar.value = this.camera.far;
   this.uniforms.cameraTanHalfFov.value = Math.tan(THREE.MathUtils.degToRad(this.camera.fov) * .5);
   r.setRenderTarget(this.target);
   r.render(this.scene, this.camera);
   r.setRenderTarget(null);
   this.quad.render(r);
 }

 dispose() {
   this.target.dispose();
   this.material.dispose();
   this.quad.dispose();
 }
}
