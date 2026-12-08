#!/bin/sh
# tools/build-cool.sh [--tests] [<branch>]: tools/build.sh, throttled (nice 15, 2 workers) so the Mac stays cool.
exec "$(dirname "$0")/build.sh" --cool "$@"
