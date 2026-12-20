$ErrorActionPreference = 'Stop'
docker stop carelink-app carelink-local-db-1
exit $LASTEXITCODE
