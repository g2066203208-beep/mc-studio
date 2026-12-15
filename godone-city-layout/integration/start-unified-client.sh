#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
test "$(realpath run/mods)" = "$(realpath ../mods)" || { echo 'Wrong mods folder, aborting.' >&2; exit 2; }
test -s .offscreen-native/libglfw.so
exec 9>"$PWD/.offscreen-native/client.lock"
flock -n 9 || { echo 'The unified client is already running.' >&2; exit 1; }
export JAVA_HOME="$PWD/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64" GRADLE_USER_HOME="$PWD/.gradle-home"
export PATH="$JAVA_HOME/bin:$PATH" EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=4 ALSOFT_DRIVERS=null
export XDG_CACHE_HOME="$PWD/.offscreen-native/cache"; mkdir -p "$XDG_CACHE_HOME"
# Cloud software graphics: use the verified local Vulkan ICD if present. Never spoof GL/GLSL versions.
if [ -s "$PWD/.offscreen-native/mesa-zink/libvulkan_lvp.so" ]; then
  icd="$PWD/.offscreen-native/cache/godone-lavapipe-icd.json"
  printf '{"ICD":{"api_version":"1.4.305","library_path":"%s"},"file_format_version":"1.0.0"}\n' \
    "$PWD/.offscreen-native/mesa-zink/libvulkan_lvp.so" > "$icd"
  export VK_ICD_FILENAMES="$icd" GALLIUM_DRIVER=zink
elif grep -q '^enableRendering = true$' run/config/voxy-client.toml; then
  echo 'This cloud client needs the verified local Zink/Vulkan runtime for Voxy rendering.' >&2
  exit 3
fi
export JAVA_TOOL_OPTIONS="-Dorg.lwjgl.glfw.libname=$PWD/.offscreen-native/libglfw.so"
if [ "${GODONE_CITY_PREVIEW:-0}" = 1 ] && [ -n "${GODONE_CITY_CAPTURE_DIR:-}" ]; then
  [[ "$GODONE_CITY_CAPTURE_DIR" =~ ^/tmp/[A-Za-z0-9._-]+$ ]] || exit 4
  export JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dgodone.city.capture.dir=$GODONE_CITY_CAPTURE_DIR"
fi
args=()
if [ "${1:-}" = AeronauticsDev ] && [ "$#" -eq 1 ] && [ -f run/saves/AeronauticsDev/level.dat ]; then
 args=(-PquickWorld=AeronauticsDev)
 if [ "${GODONE_CITY_PREVIEW:-0}" = 1 ]; then args+=(-PgodoneCityPreview); fi
elif [ "${1:-}" = --create-singleplayer ] && [ "$#" -eq 1 ]; then
 if [ -n "$(find run/saves -mindepth 1 -maxdepth 1 -print -quit)" ]; then
   echo 'A save already exists. Refusing to create another.' >&2; exit 2
 fi
 args=(-PgodoneCityPreview -PgodoneFreshWorld)
elif [ "$#" -ne 0 ]; then echo 'Unknown or missing save. No new world will be created.' >&2; exit 2; fi
layer=()
if [ -f ../mods/sodium-0.8.13-beta.2-runtime.jar ]; then
  test -f .unified-profile/sodium-layer.init.gradle
  layer=(-I .unified-profile/sodium-layer.init.gradle)
fi
toolchain/gradle-9.2.1/bin/gradle "${layer[@]}" --offline --no-daemon --console=plain -x downloadAssets runClient "${args[@]}"
