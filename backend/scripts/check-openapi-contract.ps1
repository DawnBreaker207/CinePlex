param(
    [switch]$Update
)

$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot '..')
try {
    if ($Update) {
        .\mvnw.cmd test -pl dawn-web -am -Dgroups=contract -Dtest=OpenApiContractSnapshotTest -DupdateOpenApiSnapshot=true
    } else {
        .\mvnw.cmd test -pl dawn-web -am -Dgroups=contract -Dtest=OpenApiContractSnapshotTest
    }
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
