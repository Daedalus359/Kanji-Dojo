#!/usr/bin/env bash
set -Eeuo pipefail

JDK_VERSION="${JDK_VERSION:-17}"
INSTALL_ROOT="${INSTALL_ROOT:-$HOME/kanji_dojo_fork}"
DESTINATION="$INSTALL_ROOT/Kanji-Dojo"
REPOSITORY_URL="https://github.com/Daedalus359/Kanji-Dojo/archive/refs/heads/develop.tar.gz"

if [[ "$(uname -m)" != "x86_64" ]]; then
  echo "Error: Kanji Dojo setup currently requires a 64-bit x86_64 Ubuntu installation." >&2
  exit 1
fi

if [[ -r /etc/os-release ]]; then
  . /etc/os-release
  if [[ "${ID:-}" != "ubuntu" ]] && [[ "${ID_LIKE:-}" != *ubuntu* ]]; then
    echo "Error: This script supports Ubuntu." >&2
    exit 1
  fi
else
  echo "Error: Unable to identify the operating system." >&2
  exit 1
fi

if [[ "$JDK_VERSION" != "17" && "$JDK_VERSION" != "21" ]]; then
  echo "Error: JDK_VERSION must be 17 or 21." >&2
  exit 1
fi

java_major_version() {
  command -v java >/dev/null 2>&1 || return 1
  java -version 2>&1 | sed -n '1s/.*"\([0-9][0-9]*\).*/\1/p'
}

CURRENT_JAVA="$(java_major_version || true)"

if [[ -n "$CURRENT_JAVA" ]] && (( CURRENT_JAVA >= JDK_VERSION )); then
  echo "Java $CURRENT_JAVA found."
else
  echo "Installing OpenJDK $JDK_VERSION..."
  sudo apt-get update
  sudo apt-get install -y "openjdk-${JDK_VERSION}-jdk"
fi

if [[ -d "$DESTINATION" ]]; then
  if [[ ! -f "$DESTINATION/gradlew" ]]; then
    echo "Error: $DESTINATION exists but does not look like Kanji Dojo." >&2
    exit 1
  fi
  echo "Repository already present: $DESTINATION"
else
  mkdir -p "$INSTALL_ROOT"
  TEMP_ARCHIVE="$(mktemp --suffix=.tar.gz)"
  trap 'rm -f "$TEMP_ARCHIVE"' EXIT

  echo "Downloading Kanji Dojo (develop)..."
  curl -fL "$REPOSITORY_URL" -o "$TEMP_ARCHIVE"

  TEMP_DIRECTORY="$(mktemp -d)"
  trap 'rm -f "$TEMP_ARCHIVE"; rm -rf "$TEMP_DIRECTORY"' EXIT
  tar -xzf "$TEMP_ARCHIVE" -C "$TEMP_DIRECTORY"

  DOWNLOADED_REPOSITORY="$TEMP_DIRECTORY/Kanji-Dojo-develop"
  if [[ ! -f "$DOWNLOADED_REPOSITORY/gradlew" ]]; then
    echo "Error: The downloaded archive did not contain the expected repository files." >&2
    exit 1
  fi

  mv "$DOWNLOADED_REPOSITORY" "$DESTINATION"
  echo "Installed repository: $DESTINATION"
fi

chmod +x "$DESTINATION/gradlew"

# Confirm the selected JDK exists and report it before attempting Gradle.
JAVA_VERSION="$(java_major_version || true)"
if [[ -z "$JAVA_VERSION" ]] || (( JAVA_VERSION < JDK_VERSION)); then
  echo "Error: JDK $JDK_VERSION or newer is required, but java was not found." >&2
  echo "Open a new terminal and rerun this script." >&2
  exit 1
fi

echo
echo "Setup complete."
echo "Launch with:"
echo "  cd \"$DESTINATION\""
echo "  ./gradlew desktopApp:run --stacktrace"
echo
echo "The first Gradle run downloads dependencies and may take several minutes."
