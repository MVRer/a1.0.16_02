#!/bin/sh
# tools/clean-worktrees.sh [--into <branch>] [--yes]
#
# Removes finished worktrees (their folders, build/ and run/ included) and keeps every branch. A worktree is finished
# when all of these hold:
#   - it is not the main checkout nor the one that has <into> or main checked out, and git has not locked it (a
#     running agent's worktree is locked);
#   - it has no uncommitted or untracked changes;
#   - its HEAD is already in <into> (default: self-created) or in main;
#   - no process has its working directory inside it (a build, a game, a shell).
# Without --yes it only lists what it would remove. Afterwards: git worktree prune.
set -eu

into="self-created"; yes=0
while [ $# -gt 0 ]; do
	case "$1" in
		--into) into="$2"; shift 2 ;;
		--yes) yes=1; shift ;;
		-h|--help) sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
		*) echo "unknown option $1" >&2; exit 2 ;;
	esac
done

main_wt="$(git worktree list --porcelain | awk '/^worktree /{print substr($0,10); exit}')"
cwds="$(lsof -a -d cwd -Fn 2>/dev/null | sed -n 's/^n//p' || true)"
removed=0; kept=0
git worktree list --porcelain | awk '
	/^worktree /{w=substr($0,10); h=""; b=""; l=0}
	/^HEAD /{h=$2}
	/^branch /{b=substr($0,8)}
	/^locked/{l=1}
	/^$/{if (w!="") print w "\t" h "\t" b "\t" l; w=""}
	END{if (w!="") print w "\t" h "\t" b "\t" l}' > "${TMPDIR:-/tmp}/a1016-wt.$$"
while IFS="$(printf '\t')" read -r wt head ref locked; do
	[ "$wt" = "$main_wt" ] && continue
	name="${ref#refs/heads/}"
	why=""
	if [ "$locked" = 1 ]; then why="locked"
	elif [ "$name" = "$into" ] || [ "$name" = main ]; then why="the $name checkout"
	elif [ ! -d "$wt" ]; then why="missing (git worktree prune drops it)"
	elif [ -n "$(git -C "$wt" status --porcelain 2>/dev/null)" ]; then why="has changes"
	elif ! git merge-base --is-ancestor "$head" "$into" 2>/dev/null && ! git merge-base --is-ancestor "$head" main 2>/dev/null; then why="not merged into $into"
	elif printf '%s\n' "$cwds" | awk -v w="$wt" '$0==w || index($0, w "/")==1 {f=1} END {exit !f}'; then why="in use"
	fi
	if [ -n "$why" ]; then
		kept=$((kept + 1)); echo "keep    $wt ($name): $why"
	elif [ "$yes" = 1 ]; then
		git worktree remove --force "$wt" && removed=$((removed + 1)) && echo "removed $wt ($name; the branch stays)"
	else
		removed=$((removed + 1)); echo "remove  $wt ($name)"
	fi
done < "${TMPDIR:-/tmp}/a1016-wt.$$"
rm -f "${TMPDIR:-/tmp}/a1016-wt.$$"
git worktree prune
if [ "$yes" = 1 ]; then echo "$removed removed, $kept kept"; else echo "$removed to remove, $kept kept (run again with --yes)"; fi
