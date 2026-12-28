#!/usr/bin/env bash
# Gets the GraalVM the native app is made with (always the same one), checks it, and says where it is.
set -euo pipefail
# (There's no unzip on GitHub's Windows machines, but there is a JDK.)
case "$RUNNER_OS" in
  Windows) file=windows-x64_bin.zip; sum=1f534c46337f838880553c47f973a3d769b4058036288afcec930e2abddf06a1 ;;
  *) file=linux-aarch64_bin.tar.gz; sum=d8e6edf0009bb5d70c6a670eb030d36aa804795427306434c0f7f63c01435307 ;;
esac
cd "$RUNNER_TEMP"
curl -fsSL --retry 3 -o "graalvm-$file" "https://github.com/graalvm/graalvm-ce-builds/releases/download/graal-25.6.5.1/graalvm-community-jdk-25i6-25.0.5.1_$file"
echo "$sum *graalvm-$file" | sha256sum -c -
mkdir graalvm
if [ "$RUNNER_OS" = Windows ]; then (cd graalvm && "$JAVA_HOME/bin/jar" xf "../graalvm-$file"); else tar -xzf "graalvm-$file" -C graalvm; fi
home="$PWD/$(ls -d graalvm/*/)"
[ "$RUNNER_OS" = Windows ] && home=$(cygpath -m "$home")
echo "GRAALVM_HOME=${home%/}" >> "$GITHUB_ENV"
