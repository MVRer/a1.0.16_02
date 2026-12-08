#!/bin/sh
# tools/build.sh [--cool] [--tests] [<branch>]
#
# Builds the mod jar and prints its path. Full speed: every core, normal priority.
#   (no flag)  compile + jar only (`assemble`): no game tests. Seconds when warm, a few minutes on a cold folder.
#   --tests    the whole check (`build`): the jar plus the full game test suite (~8 min). Use before a merge.
#   --cool     low priority (nice 15), 2 Gradle workers and a one-off daemon, so the Mac stays cool and usable.
#              tools/build-cool.sh is this script with --cool.
#   <branch>   build that branch instead of this checkout. Your checkout never switches branch: the branch is built where
#              it is already checked out, else in .claude/worktrees/build-<branch>, which is kept between runs so Loom's
#              Minecraft setup and the compiled classes stay warm (a fresh folder redoes them: that is the slow part).
set -eu

cool=0; tests=0; branch=""
for a in "$@"; do
	case "$a" in
		--cool) cool=1 ;;
		--tests) tests=1 ;;
		-h|--help) sed -n '2,13p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
		-*) echo "unknown option $a" >&2; exit 2 ;;
		*) branch="$a" ;;
	esac
done

here="$(git rev-parse --show-toplevel)"
dir="$here"
if [ -n "$branch" ] && [ "$branch" != "$(git -C "$here" branch --show-current)" ]; then
	git -C "$here" rev-parse --verify --quiet "refs/heads/$branch" >/dev/null || { echo "no branch $branch" >&2; exit 2; }
	dir="$(git -C "$here" worktree list --porcelain | awk -v b="refs/heads/$branch" '/^worktree /{w=substr($0,10)} $0=="branch "b{print w; exit}')"
	if [ -z "$dir" ]; then
		main="$(dirname "$(cd "$(git -C "$here" rev-parse --git-common-dir)" && pwd)")"
		dir="$main/.claude/worktrees/build-$(printf %s "$branch" | tr '/' '-')"
		if [ -d "$dir" ]; then
			[ -z "$(git -C "$dir" status --porcelain --untracked-files=no)" ] || { echo "$dir has local changes; not touching it" >&2; exit 1; }
			git -C "$dir" checkout -q --detach "refs/heads/$branch"
		else
			git -C "$here" worktree add -q --detach "$dir" "refs/heads/$branch"
		fi
	elif [ -n "$(git -C "$dir" status --porcelain --untracked-files=no)" ]; then
		echo "note: $dir has uncommitted changes; they are in this jar" >&2
	fi
	echo "building $branch in $dir" >&2
fi
cd "$dir"

task=assemble
[ "$tests" = 1 ] && task=build

if [ "$cool" = 1 ]; then
	# --no-daemon: a niced daemon would stay niced and slow down later full-speed builds that reuse it.
	nice -n 15 ./gradlew "$task" --max-workers=2 --no-daemon
else
	./gradlew "$task" --max-workers="$(sysctl -n hw.ncpu 2>/dev/null || nproc)"
fi

version="$(sed -n 's/^version=//p' gradle.properties)"
jar="$dir/build/libs/a1016_02-$version.jar"
[ -f "$jar" ] || jar="$(ls -t "$dir"/build/libs/*.jar | grep -v -- '-sources\.jar$' | head -1)"
echo "$jar"
