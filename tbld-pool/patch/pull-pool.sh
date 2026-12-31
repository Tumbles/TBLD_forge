#!/bin/bash
# Brings the game server's checkout (/opt/tbld-forge) up to origin, fast-forward only, so that one file the running game
# re-reads while it runs (tokens.txt) is replaced in a single step: every other file is updated first (so a new picture is in
# place before tokens.txt names it), then the file is written to a temp file in its own folder and renamed over the old one.
# A plain `git pull` rewrites it in place and a game reading it at that moment could see half of it.
# A picture that is replaced (same name, new bytes) is swapped the same way, after the new ones, so a game never serves half of it.
# Usage: pull-pool.sh <repo dir> <the swapped file, relative to the repo>
# Prints "changed-res: <path>" for every changed file under forge-gui/res, then "pulled" (or "up to date").
set -e
cd "$1"; F="$2"
git fetch -q origin
OLD=$(git rev-parse HEAD); NEW=$(git rev-parse '@{u}')
if [ "$OLD" = "$NEW" ]; then echo "up to date"; exit 0; fi
git merge-base --is-ancestor "$OLD" "$NEW" || { echo "not a fast-forward"; exit 1; }
git diff --name-only "$OLD" "$NEW" -- forge-gui/res | sed 's/^/changed-res: /'
if [ -n "$(git status --porcelain --untracked-files=no)" ]; then echo "checkout has uncommitted changes"; exit 3; fi
if git diff --quiet "$OLD" "$NEW" -- "$F"; then git merge --ff-only -q "$NEW"; echo pulled; exit 0; fi
T=$(mktemp); D=$(mktemp)
PICS=forge-gui/res/tbld/pics
git diff -z --name-only --no-renames --diff-filter=A "$OLD" "$NEW" -- . ":(exclude)$F" > "$T"
git diff -z --name-only --no-renames --diff-filter=MT "$OLD" "$NEW" -- . ":(exclude)$F" ":(exclude)$PICS" >> "$T"
git diff -z --name-only --no-renames --diff-filter=D "$OLD" "$NEW" -- . ":(exclude)$F" > "$D"
[ -s "$T" ] && git checkout "$NEW" --pathspec-from-file="$T" --pathspec-file-nul
[ -s "$D" ] && git rm -q -f --pathspec-from-file="$D" --pathspec-file-nul
rm -f "$T" "$D"
git diff -z --name-only --no-renames --diff-filter=MT "$OLD" "$NEW" -- "$PICS" | while IFS= read -r -d '' P; do
  git show "$NEW:$P" > "$P.tmp.$$"; mv -f "$P.tmp.$$" "$P"; git add -- "$P"
done
git show "$NEW:$F" > "$F.tmp.$$"
mv -f "$F.tmp.$$" "$F"
git add -- "$F"
git reset -q --soft "$NEW"
echo pulled
