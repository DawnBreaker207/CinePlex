#!/usr/bin/env bash
set -euo pipefail

UPDATE=false
for arg in "$@"; do
  case "$arg" in
    -u|--update) UPDATE=true ;;
    *)
      echo "Unknown option: $arg" >&2
      echo "Usage: $0 [--update]" >&2
      exit 1
      ;;
  esac
done

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR/.."

if [[ "$UPDATE" == "true" ]]; then
  ./mvnw test -pl dawn-web -am -Dgroups=contract -Dtest.excludedGroups= -Dspring.profiles.active=test -Dtest=OpenApiContractSnapshotTest -DupdateOpenApiSnapshot=true
else
  ./mvnw test -pl dawn-web -am -Dgroups=contract -Dtest.excludedGroups= -Dspring.profiles.active=test -Dtest=OpenApiContractSnapshotTest
fi
