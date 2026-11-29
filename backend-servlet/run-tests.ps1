$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = Split-Path -Parent $scriptDir
$outDir = Join-Path $scriptDir "build\classes"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$sources = @(
    Get-ChildItem (Join-Path $scriptDir "servlet-api-compat") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
    Get-ChildItem (Join-Path $scriptDir "src\main\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
    Get-ChildItem (Join-Path $scriptDir "src\test\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
    Join-Path $repoRoot "app\src\main\java\com\arstudio\model\geometry\ARGeometry.java"
    Join-Path $repoRoot "app\src\main\java\com\arstudio\model\geometry\AbstractGeometry.java"
    Join-Path $repoRoot "app\src\main\java\com\arstudio\model\geometry\PrimitiveGeometry.java"
    Join-Path $repoRoot "app\src\main\java\com\arstudio\model\geometry\CompoundGeometry.java"
    Join-Path $repoRoot "app\src\main\java\com\arstudio\exception\ARCustomException.java"
    Join-Path $repoRoot "app\src\main\java\com\arstudio\exception\DatabaseOperationException.java"
    Join-Path $repoRoot "app\src\main\java\com\arstudio\exception\SurfaceNotDetectedException.java"
)

javac -d $outDir $sources
java -cp $outDir com.arstudio.backend.Review2TestSuite
