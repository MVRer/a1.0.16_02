#!/usr/bin/env python3
"""A git merge driver for JSON files whose lists only collect entries, such as the game tests' fabric.mod.json
(every worker adds its test classes to the same "fabric-gametest" list, so plain text merges conflict at the list's end).

    git -c merge.a1016-json-lists.driver="python3 tools/merge_json_lists.py %O %A %B %P" merge <branch>

tools/merge-worker.sh passes that -c itself; .gitattributes names the files. Without the -c, git merges them as text.

The merge: objects key by key; a value only one side changed takes that side; two lists that both changed become ours,
minus what theirs removed, plus what theirs added (in theirs' order). Anything else both sides changed differently is a
real conflict: the driver writes git's usual conflict markers and exits 1.
"""
import json
import subprocess
import sys

CONFLICT = object()
MISSING = object()


def same(a, b):
    if a is MISSING or b is MISSING:
        return a is b
    return json.dumps(a, sort_keys=True) == json.dumps(b, sort_keys=True)


def merge_lists(base, ours, theirs):
    base = base if isinstance(base, list) else []
    key = lambda v: json.dumps(v, sort_keys=True)
    base_keys = {key(v) for v in base}
    theirs_keys = {key(v) for v in theirs}
    removed = base_keys - theirs_keys
    out = [v for v in ours if key(v) not in removed]
    have = {key(v) for v in out}
    for v in theirs:
        k = key(v)
        if k not in base_keys and k not in have:
            out.append(v)
            have.add(k)
    return out


def merge(base, ours, theirs):
    """A value (MISSING: the key is absent on that side) merged three ways, or CONFLICT."""
    if same(ours, theirs):
        return ours
    if same(base, ours):
        return theirs
    if same(base, theirs):
        return ours
    if isinstance(ours, list) and isinstance(theirs, list):
        return merge_lists(base, ours, theirs)
    if isinstance(ours, dict) and isinstance(theirs, dict):
        base = base if isinstance(base, dict) else {}
        out = {}
        for k in list(ours.keys()) + [k for k in theirs.keys() if k not in ours]:
            v = merge(base.get(k, MISSING), ours.get(k, MISSING), theirs.get(k, MISSING))
            if v is CONFLICT:
                return CONFLICT
            if v is not MISSING:
                out[k] = v
        return out
    return CONFLICT


def main():
    base_path, ours_path, theirs_path = sys.argv[1:4]
    name = sys.argv[4] if len(sys.argv) > 4 else ours_path
    try:
        texts = [open(p, encoding="utf-8").read() for p in (base_path, ours_path, theirs_path)]
        base, ours, theirs = [json.loads(t) if t.strip() else {} for t in texts]
    except (OSError, ValueError):
        result = CONFLICT
    else:
        result = merge(base, ours, theirs)
    if result is CONFLICT:
        # git's own text merge, with markers, for a person to resolve.
        code = subprocess.call(["git", "merge-file", "-L", "ours", "-L", "base", "-L", "theirs", ours_path, base_path, theirs_path])
        print(f"merge_json_lists: {name}: both sides changed the same value; left conflict markers", file=sys.stderr)
        return 1 if code != 0 else 0
    indent = "\t" if "\n\t" in texts[1] else 2
    with open(ours_path, "w", encoding="utf-8") as f:
        f.write(json.dumps(result, indent=indent, ensure_ascii=False) + "\n")
    print(f"merge_json_lists: {name}: merged the lists of both sides", file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
