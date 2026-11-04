#!/usr/bin/env bash
# Keeps the Marmalade engine modules close to upstream instead of being a hard fork.
#
#   tools/marmalade-sync.sh pull <stt|tts> <upstream-checkout>
#       Re-copies the engine packages (list below) from an upstream checkout of
#       maxwhipw/marmalade-{stt,tts}-android into marmalade-<x>/src/main, then re-applies Iris's own
#       changes from marmalade-<x>/iris-patches/*.patch. Review `git diff`, build, test on a device.
#   tools/marmalade-sync.sh diff <stt|tts> <upstream-checkout>
#       Regenerates iris-patches/ from the current module vs. the upstream checkout (run after you edit
#       a ported file; every Iris change must stay small and be marked `Iris:`).
#
# Upstream commits used for the current snapshot: see docs/UPSTREAM-MARMALADE.md.
set -euo pipefail
cmd=${1:?pull|diff}; mod=${2:?stt|tts}; up=${3:?path to upstream checkout}
root=$(cd "$(dirname "$0")/.." && pwd)
dst="$root/marmalade-$mod/src/main"
src="$up/app/src/main"
J=java/app/marmalade/$mod

case $mod in
  stt) PKGS="$J/speech $J/install $J/data $J/system $J/util $J/di $J/recognizer java/com
            $J/MarmaladeSttApplication.kt $J/RemovedEngines.kt $J/ui/ByteFormat.kt" ;;
  tts) PKGS="$J/engine $J/audio $J/install $J/preprocessing $J/playback $J/data $J/lang $J/phonemizer
            $J/perf $J/service $J/util $J/di $J/MarmaladeTtsApplication.kt" ;;
  *) echo "unknown module $mod"; exit 1 ;;
esac
# Files that exist upstream but are deliberately not ported (UI, IME, system-service entry points...).
EXCLUDE_STT="$J/recognizer/RecognizeSpeechSheet.kt $J/recognizer/RecognizeSpeechActivity.kt $J/recognizer/MarmaladeRecognitionService.kt $J/data/AppearanceSettings.kt"
EXCLUDE_TTS="$J/service/CheckVoiceDataActivity.kt $J/service/GetSampleTextActivity.kt"
EXCL=$([ "$mod" = stt ] && echo "$EXCLUDE_STT" || echo "$EXCLUDE_TTS")

if [ "$cmd" = pull ]; then
  for p in $PKGS; do
    [ -e "$src/$p" ] || { echo "missing upstream: $p"; continue; }
    mkdir -p "$dst/$(dirname "$p")"; rm -rf "$dst/$p"; cp -r "$src/$p" "$dst/$p"
  done
  for e in $EXCL; do rm -f "$dst/$e"; done
  # TTS: BuildTypeEngines / EngineDevKnobs / NarratorCapture live in the release source set upstream.
  if [ "$mod" = tts ]; then cp "$up/app/src/release/java/app/marmalade/tts/engine/"*.kt "$dst/$J/engine/";
     cp "$up/app/src/release/java/app/marmalade/tts/service/NarratorCapture.kt" "$dst/$J/service/"; fi
  for pf in "$root"/marmalade-$mod/iris-patches/*.patch; do
    [ -e "$pf" ] || continue
    (cd "$dst" && patch -p1 --no-backup-if-mismatch < "$pf") || echo "PATCH FAILED: $pf (resolve by hand)"
  done
  echo "pulled. Now: build, review git diff, test."
elif [ "$cmd" = diff ]; then
  rm -f "$root"/marmalade-$mod/iris-patches/*.patch
  for p in $PKGS; do
    [ -f "$src/$p" ] && files="$p" || files=$(cd "$src" && find "$p" -type f 2>/dev/null)
    for f in $files; do
      [ -f "$dst/$f" ] || continue
      if ! diff -q "$src/$f" "$dst/$f" >/dev/null; then
        name=$(echo "$f" | tr '/' '_')
        diff -u --label "a/$f" --label "b/$f" "$src/$f" "$dst/$f" > "$root/marmalade-$mod/iris-patches/$name.patch" || true
      fi
    done
  done
  ls "$root"/marmalade-$mod/iris-patches
fi
