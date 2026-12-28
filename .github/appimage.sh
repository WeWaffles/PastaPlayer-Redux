#!/usr/bin/env bash
# Packs the native app for Linux on ARM64 as one file that runs on any distribution, with nothing to install.
#
#   bash .github/appimage.sh <the app's folder> <the file to make>
#
# Takes squashfs-tools, libva2 and libva-drm2.
set -euo pipefail
app=$1 out=$2
here=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
dir="$work/PastaPlayer.AppDir"

# What opens the file when it's run. Always the same one, and it doesn't need FUSE's library installed.
curl -fsSL --retry 3 -o "$work/runtime" https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime-aarch64
echo "00cbdfcf917cc6c0ff6d3347d59e0ca1f7f45a6df1a428a0d6d8a78664d87444 *$work/runtime" | sha256sum -c -

mkdir -p "$dir/app" "$dir/libva"
cp -a "$app/." "$dir/app/"
# FFmpeg asks for these, and not every computer has them.
for lib in libva.so.2 libva-drm.so.2; do cp -L "/usr/lib/aarch64-linux-gnu/$lib" "$dir/libva/$lib"; done
cp /usr/share/doc/libva2/copyright "$dir/libva/copyright"
cp "$here/desktop/icons/PastaPlayer.png" "$dir/pastaplayer.png"
ln -s pastaplayer.png "$dir/.DirIcon"
cat > "$dir/pastaplayer.desktop" <<'END'
[Desktop Entry]
Type=Application
Name=PastaPlayer
Comment=A Material 3 Expressive music player
Exec=PastaPlayer
Icon=pastaplayer
Categories=AudioVideo;Audio;Player;
Terminal=false
END
cat > "$dir/AppRun" <<'END'
#!/bin/sh
here=$(dirname "$(readlink -f "$0")")
# The computer's own, if it has them: they fit its graphics drivers.
if ! PATH="$PATH:/usr/sbin:/sbin" ldconfig -p 2>/dev/null | grep -q 'libva-drm\.so\.2'; then
  export LD_LIBRARY_PATH="$here/libva${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
fi
exec "$here/app/bin/PastaPlayer" "$@"
END
chmod 755 "$dir/AppRun"

mksquashfs "$dir" "$work/files" -comp zstd -Xcompression-level 19 -root-owned -noappend -no-progress -quiet
cat "$work/runtime" "$work/files" > "$out"
chmod 755 "$out"
rm -rf "$work"
ls -l "$out"
