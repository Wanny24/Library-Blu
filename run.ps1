param(
    [ValidateRange(1, 65535)]
    [int]$Port = 8080
)

$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath $PSScriptRoot
try {
    & .\mvnw.cmd -B -q -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }
    Write-Output "Menjalankan E-Library Kampus di http://127.0.0.1:$Port"
    java -jar .\target\elibrary.jar "--server.port=$Port"
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
