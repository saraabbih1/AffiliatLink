#!/usr/bin/env bash
set -euo pipefail
cd /opt/affiliatelink-docker
TAG="${1:-}"
[[ "$TAG" =~ ^ci-[0-9]+$ ]] || exit 2
test -f .image-tag
exec 9>.cd.lock
flock -n 9 || { echo "Deploiement deja en cours"; exit 1; }
D=(docker)
docker info >/dev/null 2>&1 || D=(sudo -n docker)
F=(-f compose.prod.yaml)
[[ ! -f compose.low-memory.yaml ]] || F+=(-f compose.low-memory.yaml)
CANDIDATE=$(mktemp .image-tag.XXXXXX)
trap 'rm -f "$CANDIDATE"' EXIT
printf 'APP_IMAGE_TAG=%s\n' "$TAG" > "$CANDIDATE"
unset APP_IMAGE_TAG
compose() {
  local tagfile="$1"; shift
  "${D[@]}" compose --env-file .env --env-file "$tagfile" "${F[@]}" "$@"
}
healthy() {
  for i in $(seq 1 40); do
    if curl -fsS --max-time 4 http://127.0.0.1:8082/actuator/health |
       grep -Eq '"status"[[:space:]]*:[[:space:]]*"UP"'; then
      return 0
    fi
    sleep 3
  done
  return 1
}
compose "$CANDIDATE" config --quiet
compose "$CANDIDATE" pull app
if compose "$CANDIDATE" up -d --no-deps app && healthy; then
  mv "$CANDIDATE" .image-tag
  echo "Deploiement reussi : $TAG"
  compose .image-tag ps
else
  echo "Echec du health check : rollback"
  if compose .image-tag up -d --no-deps --pull never app && healthy; then
    echo "Rollback valide"
  else
    echo "Rollback non valide : intervention requise"
  fi
  exit 1
fi