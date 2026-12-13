#!/bin/sh
set -eu

{
    printf '%s\t' "$@"
    printf '\n'
} >> "$WSL_FIXTURE_CALLS"

if [ "${1:-}" = '-d' ]; then
    shift 2
fi

case "$*" in
    '-e sudo -n apt update')
        printf '%s' "$WSL_FIXTURE_UPDATE_ERROR" >&2
        exit "$WSL_FIXTURE_UPDATE_EXIT"
        ;;
    '-e sudo -n apt list --upgradable')
        printf '%s\n' "$WSL_FIXTURE_LIST_OUTPUT"
        exit "$WSL_FIXTURE_LIST_EXIT"
        ;;
    *)
        printf 'Unexpected WSL arguments: %s\n' "$*" >&2
        exit 99
        ;;
esac
