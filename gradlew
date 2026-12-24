#!/bin/sh
# Gradle wrapper (minimal). Delegates to installed gradle if wrapper jar missing.
if [ -x "$(command -v gradle)" ]; then
  exec gradle "$@"
else
  echo "gradle not found" >&2
  exit 1
fi
