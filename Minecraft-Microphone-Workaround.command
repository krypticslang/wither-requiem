#!/bin/bash
# Simple Voice Chat on macOS: launches the Minecraft Launcher from Terminal so that
# macOS asks for (and remembers) microphone access for Terminal, which Minecraft inherits.
# Run Minecraft through this file every time you want to use Simple Voice Chat.
# Keep this Terminal window open while you play.
LAUNCHER="/Applications/Minecraft.app/Contents/MacOS/launcher"
if [ ! -x "$LAUNCHER" ]; then
  echo "Minecraft Launcher not found at $LAUNCHER"
  read -n 1 -s -r -p "Press any key to close..."
  exit 1
fi
exec "$LAUNCHER"
