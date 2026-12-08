#!/bin/sh
# Builds every loader/version of the mod and collects the jars in release/jars/.
#   tools/build_all.sh            all builds
#   tools/build_all.sh fabric-26.3 forge-1.20.1   only these
cd "$(dirname "$0")/.." || exit 1
builds="$*"
[ -z "$builds" ] && builds=$(ls -d neoforge-* fabric-* forge-* 2>/dev/null)
mkdir -p release/jars
ok=0; bad=""
for b in $builds; do
  printf '%-20s ' "$b"
  if ./gw -p "$b" clean build --console=plain -q > "release/jars/.$b.log" 2>&1; then
    # the main jar only: no -sources, no -dev
    for j in "$b"/build/libs/*.jar; do
      case "$j" in *-sources.jar|*-dev.jar) ;; *) cp "$j" release/jars/ && echo "ok  $(basename "$j")";; esac
    done
    rm -f "release/jars/.$b.log"; ok=$((ok + 1))
  else
    echo "FAILED (see release/jars/.$b.log)"; bad="$bad $b"
  fi
done
echo "$ok built${bad:+, failed:$bad}"
[ -z "$bad" ]
