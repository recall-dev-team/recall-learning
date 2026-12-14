#!/usr/bin/env bash
# 배포 서버에서 main의 지정한 커밋을 반영합니다. Deploy 워크플로가 SSM으로 실행하며, 서버에서 직접 실행해도 됩니다.
#   bash deploy/deploy.sh <커밋 SHA>
# 화면을 먼저 빌드해 실패하면 컨테이너와 화면을 바꾸지 않고 끝납니다. 자동으로 되돌리지는 않습니다.
# 출력은 공개 저장소의 Actions 로그에 남습니다. 앱 로그처럼 개인정보가 섞일 수 있는 것은 출력하지 않습니다.
set -euo pipefail

main() {
  local sha=${1:?반영할 커밋 SHA를 주세요}
  cd "$(dirname "$0")/.."

  exec 9>/tmp/recall-deploy.lock
  flock -w 600 9 || { echo "다른 배포가 끝나지 않았습니다"; exit 1; }

  local before
  before=$(git rev-parse HEAD)
  git fetch --quiet origin main
  git merge-base --is-ancestor "$sha" origin/main || { echo "main에 없는 커밋입니다: $sha"; exit 1; }
  git merge --quiet --ff-only "$sha"
  echo "반영할 커밋: $(git log --oneline -1)"

  # 2GB 서버에서 MySQL, 앱과 함께 돌므로 빌드 메모리를 제한합니다.
  echo "== 화면 빌드"
  docker run --rm --memory=700m --memory-swap=1600m \
    --user "$(id -u):$(id -g)" -e HOME=/tmp \
    -v "$PWD/frontend:/work" -w /work node:24 \
    sh -c 'npm ci --no-fund --no-audit && npm run build'

  cd deploy
  echo "== 백엔드 이미지 빌드와 실행"
  docker compose up -d --build
  # nginx 설정 파일은 내용이 바뀌어도 compose가 컨테이너를 다시 만들지 않습니다.
  if ! git diff --quiet "$before" HEAD -- nginx; then
    docker compose up -d --force-recreate nginx
  fi

  echo "== 화면 반영"
  mkdir -p frontend-dist
  # index.html이 아직 없는 파일을 가리키지 않도록 assets를 먼저 복사합니다.
  cp -R ../frontend/dist/assets frontend-dist/
  cp -R ../frontend/dist/. frontend-dist/

  echo "== 상태 확인"
  local name code=000
  name=$(grep '^SERVER_NAME=' .env | cut -d= -f2-)
  for _ in $(seq 1 60); do
    # 로그인하지 않은 요청에 401이 오면 앱이 뜬 것입니다.
    code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "https://$name/api/users/me" || true)
    [ "$code" = 401 ] && break
    sleep 3
  done
  [ "$code" = 401 ] || { echo "API 응답이 401이 아닙니다: $code"; echo "서버에서 docker compose logs app으로 확인하세요"; exit 1; }
  code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "https://$name/")
  [ "$code" = 200 ] || { echo "화면 응답이 200이 아닙니다: $code"; exit 1; }
  echo "배포 완료"
}

# git merge가 이 파일을 바꿔도 실행 중인 내용이 섞이지 않도록 함수로 한 번에 읽습니다.
main "$@"; exit
