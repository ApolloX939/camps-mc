#!/bin/sh
# Builds and tests the plugin in Docker (no local Java needed): ./build.sh [gradle tasks], default "build".
# The jar ends up in build/libs/.
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W 2>/dev/null || pwd):/p" -v camps-gradle:/home/gradle/.gradle -w /p \
    gradle:8.14-jdk21 gradle --no-daemon -q "${@:-build}"
