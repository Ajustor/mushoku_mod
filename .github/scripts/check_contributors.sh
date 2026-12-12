#!/usr/bin/env bash
# Vérifie que les commits de BASE..HEAD n'ont qu'un contributeur : Ajustor. Sans BASE utilisable
# (premier push, push forcé), tout l'historique jusqu'à HEAD est vérifié.
set -euo pipefail

base=${1:-}
head=${2:-HEAD}

# Les adresses d'Ajustor, et celle de GitHub quand il committe pour lui (fusion ou édition sur le site).
authors_ok='^(alexandre\.gambier78@gmail\.com|[0-9]+\+Ajustor@users\.noreply\.github\.com|Ajustor@users\.noreply\.github\.com)$'
committers_ok='^(alexandre\.gambier78@gmail\.com|[0-9]+\+Ajustor@users\.noreply\.github\.com|Ajustor@users\.noreply\.github\.com|noreply@github\.com)$'

if [[ -z "$base" || "$base" =~ ^0+$ ]] || ! git cat-file -e "$base^{commit}" 2>/dev/null; then
  range=$head
else
  range=$base..$head
fi

bad=0
while IFS= read -r sha; do
  author=$(git log -1 --format='%ae' "$sha")
  committer=$(git log -1 --format='%ce' "$sha")
  subject=$(git log -1 --format='%h %s' "$sha")
  if ! [[ "$author" =~ $authors_ok ]]; then
    echo "::error::$subject : auteur $author"
    bad=1
  fi
  if ! [[ "$committer" =~ $committers_ok ]]; then
    echo "::error::$subject : committer $committer"
    bad=1
  fi
  if git log -1 --format='%B' "$sha" | grep -qiE '^(co-authored-by|signed-off-by):' \
      && git log -1 --format='%B' "$sha" | grep -iE '^(co-authored-by|signed-off-by):' | grep -viqE 'alexandre\.gambier78@gmail\.com|Ajustor@users\.noreply\.github\.com'; then
    echo "::error::$subject : un autre contributeur est nommé dans le message"
    bad=1
  fi
done < <(git rev-list "$range")

if [[ $bad -ne 0 ]]; then
  echo "Seul Ajustor peut contribuer à ce dépôt."
  exit 1
fi
echo "Tous les commits de $range sont d'Ajustor."
