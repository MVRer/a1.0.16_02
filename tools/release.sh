#!/bin/sh
# tools/release.sh --from <history-branch> [--onto <public-branch>] [--version <v>] [--tag <tag>] -m <message> [--push]
#
# Puts a round's work on the public branch as one commit, the way this repo publishes:
#   1. --version <v>: sets version=<v> in gradle.properties on <history-branch> and commits it there ("version <v>"),
#      so the jar's version is part of the tested tree.
#   2. Builds <history-branch> in its own worktree with ./gradlew build: the whole suite, then the jar
#      (build/libs/a1016_02-<version>.jar). A failed build stops here.
#   3. Makes one commit whose tree is <history-branch>'s, whose parent is <public-branch> (default: self-created), with
#      the neutral -m message, and moves <public-branch> to it (fast-forward only). <history-branch> keeps the full
#      local history, untouched.
#   4. --tag <tag>: an annotated tag on that commit, with the same message.
#   5. --push: git push origin <public-branch> [<tag>], and with a tag a GitHub release with the jar (gh release create).
#      Without --push it prints those commands instead. Pushing is the owner's call: run --push only on his word.
# <history-branch> must contain <public-branch>'s tip (start each round's history branch from the public tip).
set -eu

from=""; onto="self-created"; version=""; tag=""; message=""; push=0
while [ $# -gt 0 ]; do
	case "$1" in
		--from) from="$2"; shift 2 ;;
		--onto) onto="$2"; shift 2 ;;
		--version) version="$2"; shift 2 ;;
		--tag) tag="$2"; shift 2 ;;
		-m) message="$2"; shift 2 ;;
		--push) push=1; shift ;;
		-h|--help) sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
		*) echo "unknown option $1" >&2; exit 2 ;;
	esac
done
[ -n "$from" ] && [ -n "$message" ] || { echo "need --from <history-branch> and -m <message>" >&2; exit 2; }
git rev-parse --verify --quiet "refs/heads/$from" >/dev/null || { echo "no branch $from" >&2; exit 2; }
git rev-parse --verify --quiet "refs/heads/$onto" >/dev/null || { echo "no branch $onto" >&2; exit 2; }
git merge-base --is-ancestor "$onto" "$from" || { echo "$from does not contain $onto's tip; merge $onto into it first" >&2; exit 1; }

common="$(cd "$(git rev-parse --git-common-dir)" && pwd)"
root="$(dirname "$common")"
wt="$(git worktree list --porcelain | awk -v b="refs/heads/$from" '/^worktree /{w=substr($0,10)} $0=="branch "b{print w; exit}')"
if [ -z "$wt" ]; then
	wt="$root/.claude/worktrees/release-$(printf %s "$from" | tr '/' '-')"
	if [ -d "$wt" ]; then
		git -C "$wt" checkout --quiet "$from"
	else
		git worktree add --quiet "$wt" "$from"
	fi
fi
[ -z "$(git -C "$wt" status --porcelain --untracked-files=no)" ] || { echo "$wt has uncommitted changes" >&2; exit 1; }
echo "release worktree: $wt"

if [ -n "$version" ]; then
	sed -i '' -e "s/^version=.*/version=$version/" "$wt/gradle.properties" 2>/dev/null || sed -i -e "s/^version=.*/version=$version/" "$wt/gradle.properties"
	if [ -n "$(git -C "$wt" status --porcelain gradle.properties)" ]; then
		git -C "$wt" commit --quiet -m "version $version" gradle.properties
	fi
fi
version="$(sed -n 's/^version=//p' "$wt/gradle.properties")"

(cd "$wt" && ./gradlew build)
jar="$wt/build/libs/a1016_02-$version.jar"
[ -f "$jar" ] || { echo "no jar at $jar" >&2; exit 1; }

old="$(git rev-parse "refs/heads/$onto")"
commit="$(git commit-tree "$(git rev-parse "$from^{tree}")" -p "$old" -m "$message")"
# Move <onto> where it is checked out (so that worktree follows), else just the ref.
onto_wt="$(git worktree list --porcelain | awk -v b="refs/heads/$onto" '/^worktree /{w=substr($0,10)} $0=="branch "b{print w; exit}')"
if [ -n "$onto_wt" ]; then
	git -C "$onto_wt" merge --quiet --ff-only "$commit"
else
	git update-ref "refs/heads/$onto" "$commit" "$old"
fi
echo "$onto is now $(git log -1 --format='%h %s' "$onto") (tree of $from; $from keeps the history)"
if [ -n "$tag" ]; then
	git tag -a "$tag" -m "$message" "$commit"
	echo "tagged $tag"
fi

cmds="git push origin $onto${tag:+ $tag}"
[ -n "$tag" ] && cmds="$cmds
gh release create $tag \"$jar\" --title \"$tag\" --notes \"$message\""
if [ "$push" = 1 ]; then
	echo "$cmds" | while IFS= read -r c; do echo "+ $c"; sh -c "$c"; done
else
	echo "not pushed. To publish (on the owner's word):"
	echo "$cmds"
fi
echo "jar: $jar"
