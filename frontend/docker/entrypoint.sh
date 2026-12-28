#!/bin/sh
set -eu

mkdir -p /usr/share/nginx/html/assets
cat > /usr/share/nginx/html/assets/config.json <<EOF
{
  "apiUrl": "${API_URL:-/api/v1}"
}
EOF

exec "$@"
