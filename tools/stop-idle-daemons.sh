#!/bin/sh
# tools/stop-idle-daemons.sh [--yes]
#
# Stops the Gradle daemons that are IDLE right now (no build running in them), whoever started them, and leaves BUSY
# ones alone. ./gradlew --stop would stop every daemon of this Gradle version, busy ones included: never use it while
# someone else builds. Idle daemons also exit by themselves after 10 minutes (org.gradle.daemon.idletimeout).
# For the end of a round, when no build is about to start. Without --yes it only lists them.
set -eu
cd "$(dirname "$0")/.."
yes=0
[ "${1:-}" = "--yes" ] && yes=1
./gradlew --status 2>/dev/null | awk '$2 == "IDLE" {print $1}' | while read -r pid; do
	if [ "$yes" = 1 ]; then
		kill "$pid" 2>/dev/null && echo "stopped idle daemon $pid"
	else
		echo "idle daemon $pid ($(ps -o rss= -p "$pid" | awk '{printf "%d MB", $1/1024}'))"
	fi
done
[ "$yes" = 1 ] || echo "(run again with --yes to stop them)"
