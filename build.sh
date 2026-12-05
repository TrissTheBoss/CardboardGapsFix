#!/bin/sh
set -eu
cd "$(dirname "$0")"
server=${1:-../Test Server}
case $(uname -s) in
    MINGW*|MSYS*|CYGWIN*) sep=';' ;;
    *) sep=':' ;;
esac

classpath="$server/versions/26.3/server-26.3.jar"
for jar in "$server/mods/Cardboard-26.3.0.jar" \
    "$server"/lib/*.jar \
    "$server"/.fabric/processedMods/mixinextras-*.jar \
    "$server"/.fabric/processedMods/fabric-api-base-*.jar \
    "$server"/.fabric/processedMods/fabric-command-api-v2-*.jar \
    "$server"/.fabric/processedMods/fabric-lifecycle-events-v1-*.jar \
    "$server"/.fabric/processedMods/fabric-networking-api-v1-*.jar \
    "$server"/libraries/net/fabricmc/fabric-loader/*/*.jar \
    "$server"/libraries/com/google/code/gson/gson/*/*.jar \
    "$server"/libraries/com/mojang/authlib/*/*.jar \
    "$server"/libraries/io/netty/netty-*/*/*.jar \
    "$server"/libraries/com/mojang/brigadier/*/*.jar \
    "$server"/libraries/net/sf/jopt-simple/jopt-simple/*/*.jar \
    "$server"/libraries/org/ow2/asm/asm/*/*.jar \
    "$server"/libraries/org/ow2/asm/asm-commons/*/*.jar \
    "$server"/libraries/net/fabricmc/sponge-mixin/*/*.jar \
    "$server"/libraries/org/jspecify/jspecify/*/*.jar \
    "$server"/libraries/com/mojang/datafixerupper/*/*.jar \
    "$server"/libraries/com/google/guava/guava/*/*.jar \
    "$server"/libraries/it/unimi/dsi/fastutil/*/*.jar; do
    if [ ! -f "$jar" ]; then
        printf 'Missing %s (start the matching test server at least once).\n' "$jar" >&2
        exit 1
    fi
    classpath="$classpath$sep$jar"
done
if [ ! -f "$server/versions/26.3/server-26.3.jar" ]; then
    printf 'Missing extracted Minecraft 26.3 server JAR in %s\n' "$server" >&2
    exit 1
fi

mkdir -p build
annotations=build/annotations-26.0.2.jar
if [ ! -f "$annotations" ]; then
    curl -fsSL --max-time 30 https://repo.maven.apache.org/maven2/org/jetbrains/annotations/26.0.2/annotations-26.0.2.jar -o "$annotations.tmp"
    mv "$annotations.tmp" "$annotations"
fi
classpath="$classpath$sep$annotations"
classes=$(mktemp -d build/classes.XXXXXX)
trap 'rm -rf "$classes"' EXIT
javac --release 25 -proc:none -cp "$classpath" -d "$classes" src/main/java/*.java
jar --create --file build/cardboard-compat-patches-0.6.10.jar \
    -C "$classes" . -C src/main/resources .

if [ "${BUILD_PROBE:-0}" = 1 ]; then
    mkdir "$classes/probe"
    javac --release 25 -proc:none -cp "$server/lib/paper-api-26.3.build.249-stable.jar$sep$classpath" -d "$classes/probe" tests/*.java
    jar --create --file build/cardboard-compat-probe.jar -C "$classes/probe" . -C tests plugin.yml
fi

if [ "${BUILD_WORLDGUARD_PROBE:-0}" = 1 ]; then
    mkdir "$classes/worldguard-probe"
    javac --release 25 -proc:none -cp "$server/lib/paper-api-26.3.build.249-stable.jar$sep$classpath$sep$server/plugins/*" -d "$classes/worldguard-probe" tests/worldguard/*.java
    jar --create --file build/cardboard-worldguard-probe.jar -C "$classes/worldguard-probe" . -C tests/worldguard plugin.yml
fi
