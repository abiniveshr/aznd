#!/bin/sh
# Rebuilds the precompiled Filament materials of the 3D body from shared/src/commonMain/materials.
# Needs matc from the Filament v1.82.0 release (the version filament-kmp 0.12.0 bundles); point MATC at it.
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
MATC="${MATC:-matc}"
SRC="$ROOT/shared/src/commonMain/materials"
OUT="$ROOT/shared/src/commonMain/composeResources/files/body/materials"
mkdir -p "$OUT"
for src in "$SRC"/*.mat; do
    name="$(basename "$src" .mat)"
    "$MATC" --platform all --api opengl --api vulkan --api metal --optimize-size --output "$OUT/$name.filamat" "$src"
    echo "$name $(wc -c < "$OUT/$name.filamat") bytes"
done
