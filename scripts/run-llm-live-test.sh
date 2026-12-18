#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$PROJECT_DIR"

# BuildConfig compilation needs a full JDK with jlink. Prefer the Temurin JDK
# installed for this project, otherwise fall back to the caller's JAVA_HOME.
if [[ -d "/e/jdk-21.0.13.1+2" ]]; then
  export JAVA_HOME="/e/jdk-21.0.13.1+2"
fi
if [[ -z "${JAVA_HOME:-}" ]]; then
  echo "JAVA_HOME is not set and /e/jdk-21.0.13.1+2 was not found." >&2
  exit 1
fi

echo "Using JAVA_HOME=$JAVA_HOME"
read -r -p "请输入测试文本（直接回车使用默认示例）: " SCENE_PROMPT || true
if [[ -z "${SCENE_PROMPT:-}" ]]; then
  SCENE_PROMPT="一片绿色的森林和红色的火焰"
fi

echo "Prompt: $SCENE_PROMPT"
echo

./gradlew :app:testDebugUnitTest \
  --tests "com.example.myspatialapp.paa0abb86.SceneLlmLiveTest" \
  -PscenePrompt="$SCENE_PROMPT" \
  --console=plain
