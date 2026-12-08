#!/bin/sh
# tools/check.sh [--cool] [--base <ref>] [--all] [--dry-run]
#
# The local check before committing or merging (docs/DEV_WORKFLOW.md "CI"): the unit tests, plus the game tests of the
# packages this branch changed, in one test server. The whole game test suite is CI's job (the gate before a merge).
#   Changed = files that differ from <ref> (default: the merge base with self-created), committed or not.
#   A change to shared code (core, the mod's resources or mixins, build files) could break any game test: then only the
#   unit tests run here and the whole suite is left to CI (push, or gh workflow run build.yml --ref <branch>).
#   --all      every game test, locally (what CI runs; ~7 min, hot).
#   --cool     low priority, 2 Gradle workers (like tools/build-cool.sh).
#   --dry-run  print what would run.
set -eu

cool=0; all=0; base=""; dry=0
while [ $# -gt 0 ]; do
	case "$1" in
		--cool) cool=1; shift ;;
		--all) all=1; shift ;;
		--dry-run) dry=1; shift ;;
		--base) base="$2"; shift 2 ;;
		-h|--help) sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
		*) echo "unknown option $1" >&2; exit 2 ;;
	esac
done
cd "$(git rev-parse --show-toplevel)"
[ -n "$base" ] || base="$(git merge-base HEAD self-created 2>/dev/null || git merge-base HEAD origin/self-created)"

changed="$( { git diff --name-only "$base"; git diff --name-only; git ls-files --others --exclude-standard; } | sort -u)"
pkgs="$(printf '%s\n' "$changed" | sed -nE 's#^src/(main|gametest|test)/java/com/forzacode/a1016_02/([a-z]+)/.*#\2#p' | sort -u)"
shared="$(printf '%s\n' "$changed" | grep -E '^(build\.gradle|gradle\.properties|settings\.gradle|gradle/|src/main/resources/|src/gametest/resources/|src/main/java/com/forzacode/a1016_02/[A-Za-z0-9_]+\.java$|src/main/java/com/forzacode/a1016_02/core/)' || true)"

if [ "$all" = 1 ]; then
	tests=""
elif [ -n "$shared" ]; then
	echo "shared code changed, so any game test could break: unit tests here, the whole suite on CI (or --all here):"
	printf '  %s\n' $shared
	tests="none"
elif [ -z "$pkgs" ]; then
	tests="none"
else
	# The registered game test classes of the changed packages (subpackages included).
	tests="$(for p in $pkgs; do sed -n "s#.*\"com\.forzacode\.a1016_02\.$p\.\([A-Za-z0-9_.]*\)\".*#\1#p" src/gametest/resources/fabric.mod.json; done \
		| awk -F. '{print $NF}' | sort -u | paste -sd, -)"
	[ -n "$tests" ] || tests="none"
fi

gradle() {
	if [ "$dry" = 1 ]; then echo "would run: ./gradlew $*"; return; fi
	if [ "$cool" = 1 ]; then nice -n 15 ./gradlew "$@" --max-workers=2 --no-daemon; else ./gradlew "$@"; fi
}
if [ "$tests" = "none" ]; then
	[ -n "$shared" ] || echo "no game test package changed: unit tests only"
	gradle assemble test
elif [ -z "$tests" ]; then
	gradle assemble test runGameTest
else
	echo "game tests: $tests"
	gradle assemble test runGameTest "-Ptests=$tests"
fi
