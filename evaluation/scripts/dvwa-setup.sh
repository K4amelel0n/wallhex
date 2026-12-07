#!/bin/sh
set -eu

url="$1"
jar=$(mktemp)
trap 'rm -f "$jar"' EXIT

for _ in $(seq 1 30); do
  token=$(curl -sf -c "$jar" -b "$jar" "$url/setup.php" \
    | sed -n "s/.*name='user_token' value='\([^']*\)'.*/\1/p")
  if [ -n "$token" ] && curl -sfL -c "$jar" -b "$jar" \
      --data-urlencode "create_db=Create / Reset Database" \
      --data-urlencode "user_token=$token" \
      "$url/setup.php" | grep -q "Setup successful"; then
    echo "DVWA database created"
    exit 0
  fi
  sleep 2
done

echo "DVWA database setup failed"
exit 1
