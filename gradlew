#!/usr/bin/env sh
set -eu
APP_HOME="$(cd "$(dirname "$0")" && pwd)"
GRADLE_JAR="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
if [ -f "$GRADLE_JAR" ]; then
  exec java -Xmx1024m -jar "$GRADLE_JAR" "$@"
elif command -v gradle >/dev/null 2>&1; then
  exec gradle "$@"
else
  echo "Gradle wrapper jar and local gradle not found. Run in CI or install gradle." >&2
  exit 1
fi
