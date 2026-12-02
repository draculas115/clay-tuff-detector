#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"

echo "[1/3] Kiem tra Java 21..."
java -version

if command -v gradle >/dev/null 2>&1; then
    GRADLE_CMD="gradle"
else
    echo "[2/3] Dang tai Gradle 8.11.1..."
    mkdir -p .gradle-bin
    if [ ! -f ".gradle-bin/gradle-8.11.1/bin/gradle" ]; then
        curl -L "https://services.gradle.org/distributions/gradle-8.11.1-bin.zip" -o ".gradle-bin/gradle.zip"
        unzip -q -o ".gradle-bin/gradle.zip" -d ".gradle-bin"
    fi
    GRADLE_CMD=".gradle-bin/gradle-8.11.1/bin/gradle"
fi

echo "[3/3] Dang build file .jar..."
"$GRADLE_CMD" build

echo "THANH CONG! File .jar tai: build/libs/clay-tuff-detector-1.0.0.jar"
