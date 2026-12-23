#!/usr/bin/env bash
set -euo pipefail
GRADLE_VERSION="9.2.1"
BASE="${HOME}/.gradle/create-commerce-bootstrap"
DIST="${BASE}/gradle-${GRADLE_VERSION}"
ZIP="${BASE}/gradle-${GRADLE_VERSION}-bin.zip"

if ! command -v java >/dev/null 2>&1; then
  echo "Java 21 JDK is required." >&2
  exit 1
fi
JAVA_MAJOR="$(java -version 2>&1 | head -n 1)"
if [[ "$JAVA_MAJOR" != *'21.'* ]]; then
  echo "Java 21 is required. Found: ${JAVA_MAJOR}" >&2
  exit 1
fi
if ! command -v javac >/dev/null 2>&1 || [[ "$(javac -version 2>&1)" != *'21.'* ]]; then
  echo "A Java 21 JDK (including javac) is required." >&2
  exit 1
fi
mkdir -p "$BASE"
if [[ ! -x "$DIST/bin/gradle" ]]; then
  echo "Downloading Gradle ${GRADLE_VERSION}..."
  curl -fL "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o "$ZIP"
  unzip -oq "$ZIP" -d "$BASE"
fi
"$DIST/bin/gradle" --no-daemon clean build
JAR="build/libs/create_commerce-0.2.1-alpha.jar"
if [[ ! -f "$JAR" ]]; then
  echo "Build finished but expected mod JAR was not found: $JAR" >&2
  exit 2
fi
mkdir -p release
cp -f "$JAR" release/create_commerce-0.2.1-alpha.jar
echo "Build successful: release/create_commerce-0.2.1-alpha.jar"
