#!/bin/sh
# tools/merge-worker.sh <worker-branch> [<into>] [-m <message>] [--build]
#
# Merges a worker's finished branch into <into> (default: self-created) without touching anyone's checkout:
# - uses the worktree that already has <into> checked out, if it is clean; otherwise a merge worktree of its own at
#   <repo>/.claude/worktrees/merge-<into> (kept between merges, so its build stays incremental);
# - merges with --no-ff and a neutral message ("merge <worker-branch>" unless -m gives one);
# - resolves the game tests' fabric.mod.json (and any file .gitattributes marks merge=a1016-json-lists) with
#   tools/merge_json_lists.py: both sides' new entrypoints kept, valid JSON. Other conflicts stop the merge for a person.
# - --build runs ./gradlew build there afterwards: the whole suite on the merged code, the check a merge needs.
#
# It never pushes. Exit 0: merged (and built, with --build). Exit 1: a conflict or a failed build; the merge worktree
# is left as it is so it can be looked at (git merge --abort undoes the merge).
set -eu

usage() { sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
[ $# -ge 1 ] || usage
branch=""; into=""; message=""; build=0
while [ $# -gt 0 ]; do
	case "$1" in
		-m) message="$2"; shift 2 ;;
		--build) build=1; shift ;;
		-h|--help) usage ;;
		*) if [ -z "$branch" ]; then branch="$1"; elif [ -z "$into" ]; then into="$1"; else usage; fi; shift ;;
	esac
done
into="${into:-self-created}"
message="${message:-merge $branch}"

common="$(cd "$(git rev-parse --git-common-dir)" && pwd)"
root="$(dirname "$common")"
git rev-parse --verify --quiet "refs/heads/$branch" >/dev/null || { echo "no branch $branch" >&2; exit 2; }
git rev-parse --verify --quiet "refs/heads/$into" >/dev/null || { echo "no branch $into" >&2; exit 2; }

# The worktree that has <into> checked out, if any.
wt="$(git worktree list --porcelain | awk -v b="refs/heads/$into" '/^worktree /{w=substr($0,10)} $0=="branch "b{print w; exit}')"
if [ -z "$wt" ]; then
	wt="$root/.claude/worktrees/merge-$(printf %s "$into" | tr '/' '-')"
	if [ -d "$wt" ]; then
		git -C "$wt" checkout --quiet "$into"
	else
		git worktree add --quiet "$wt" "$into"
	fi
	echo "merge worktree: $wt"
else
	echo "merging in the worktree that has $into: $wt"
fi
if [ -n "$(git -C "$wt" status --porcelain --untracked-files=no)" ]; then
	echo "$wt has uncommitted changes; commit or clean them first" >&2
	exit 1
fi
if git -C "$wt" merge-base --is-ancestor "$branch" HEAD; then
	echo "$branch is already in $into"
	exit 0
fi

driver="python3 \"$wt/tools/merge_json_lists.py\" %O %A %B %P"
[ -f "$wt/tools/merge_json_lists.py" ] || driver="python3 \"$root/tools/merge_json_lists.py\" %O %A %B %P"
if ! git -C "$wt" -c merge.a1016-json-lists.name="JSON lists (union)" -c merge.a1016-json-lists.driver="$driver" \
		merge --no-ff --no-edit -m "$message" "$branch"; then
	echo >&2
	echo "conflicts left for a person in $wt:" >&2
	git -C "$wt" diff --name-only --diff-filter=U >&2
	exit 1
fi
# The merged registration file must still parse.
python3 -c 'import json,sys; json.load(open(sys.argv[1]))' "$wt/src/gametest/resources/fabric.mod.json"
echo "merged $branch into $into: $(git -C "$wt" log -1 --format='%h %s')"

if [ "$build" = 1 ]; then
	echo "building in $wt (the whole suite)"
	(cd "$wt" && ./gradlew build)
fi
