[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$baseline = 'cf6e7c7'
$isolation = Join-Path $repo ('backend/target/b-local/' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $isolation -Force | Out-Null

$archive = Join-Path $isolation 'baseline.zip'
git -C $repo archive --format=zip --output=$archive $baseline
if ($LASTEXITCODE -ne 0) {
    throw "The local Git object $baseline is required. Ask the team for the reviewed A baseline."
}
Expand-Archive -LiteralPath $archive -DestinationPath $isolation
$backend = Join-Path $isolation 'backend'

$package = 'src/main/java/com/shu/campusbuddy/activity'
$sources = Get-ChildItem -LiteralPath (Join-Path $repo "backend/$package") -Filter '*.java'
Copy-Item -LiteralPath ($sources | ForEach-Object FullName) -Destination (Join-Path $backend $package)

$testPackage = 'src/test/java/com/shu/campusbuddy/activity'
$testDirectory = Join-Path $backend $testPackage
New-Item -ItemType Directory -Path $testDirectory -Force | Out-Null
$tests = Get-ChildItem -LiteralPath (Join-Path $repo "backend/$testPackage") -Filter '*.java'
Copy-Item -LiteralPath ($tests | ForEach-Object FullName) -Destination $testDirectory

$resources = 'src/main/resources'
$migration = 'db/migration/V2__b_activity.sql'
Copy-Item -LiteralPath (Join-Path $repo "backend/$resources/$migration") -Destination (Join-Path $backend "$resources/$migration")
Copy-Item -LiteralPath (Join-Path $repo "backend/$resources/activity-demo") -Destination (Join-Path $backend $resources) -Recurse
Copy-Item -LiteralPath (Join-Path $repo "backend/$resources/activity-demo-tools") -Destination (Join-Path $backend $resources) -Recurse
Copy-Item -LiteralPath (Join-Path $repo 'contracts/openapi.yaml') -Destination (Join-Path $backend "$resources/activity-demo-tools/openapi.yaml")

Write-Output $backend
