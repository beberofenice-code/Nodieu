#!/bin/bash
# Gets everything Claude Code needs to run Godot and build the Android app on Linux. Usage: ./get-godot.sh [folder]
set -e
V=4.8; D=${1:-$HOME/godot-tools}; U="https://downloads.godotengine.org/?version=$V&flavor=stable"; mkdir -p "$D/sdk"; cd "$D"
if [ ! -x godot ]; then curl -fsSL -o godot.zip "$U&slug=linux.x86_64.zip&platform=linux.64"; python3 -m zipfile -e godot.zip unpacked; mv unpacked/Godot* godot; chmod +x godot; fi
T=$HOME/.local/share/godot/export_templates/$V.stable; mkdir -p "$T"
if [ ! -f "$T/android_debug.apk" ]; then curl -fsSL -o templates.tpz "$U&slug=export_templates.tpz&platform=templates"; python3 - "$T" <<'P'
import sys, zipfile
z = zipfile.ZipFile('templates.tpz')
for n in ('android_debug.apk', 'android_release.apk', 'version.txt'): open(f'{sys.argv[1]}/{n}', 'wb').write(z.read('templates/' + n))
P
fi
L=sdk/cmdline-tools/latest
if [ ! -d $L ]; then curl -fsSL -o tools.zip https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip; python3 -m zipfile -e tools.zip sdk/new; mkdir -p sdk/cmdline-tools; mv sdk/new/cmdline-tools $L; chmod +x $L/bin/*; fi
(yes || true) | $L/bin/sdkmanager --sdk_root="$D/sdk" "platform-tools" "platforms;android-36" "build-tools;36.1.0" > /dev/null
[ -f debug.keystore ] || keytool -genkeypair -keyalg RSA -alias androiddebugkey -keypass android -keystore debug.keystore -storepass android -dname "CN=Android Debug,O=Android,C=US" -validity 9999
C=$HOME/.config/godot; mkdir -p "$C"
[ -f "$C/editor_settings-$V.tres" ] || cat > "$C/editor_settings-$V.tres" <<X
[gd_resource type="EditorSettings" format=3]

[resource]
export/android/java_sdk_path = "$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
export/android/android_sdk_path = "$D/sdk"
export/android/debug_keystore = "$D/debug.keystore"
export/android/debug_keystore_user = "androiddebugkey"
export/android/debug_keystore_pass = "android"
X
echo "Ready: $D/godot"
