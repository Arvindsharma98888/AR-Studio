$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = Split-Path -Parent $scriptDir
$outDir = Join-Path $scriptDir "build\classes"
$libDir = Join-Path $scriptDir "lib"
New-Item -ItemType Directory -Force -Path $outDir, $libDir | Out-Null

function Ensure-Jar($name, $url) {
    $target = Join-Path $libDir $name
    if (-not (Test-Path $target)) {
        try { Invoke-WebRequest -Uri $url -OutFile $target -TimeoutSec 25 } catch {}
    }
}
Ensure-Jar "sqlite-jdbc-3.45.3.0.jar" "https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.45.3.0/sqlite-jdbc-3.45.3.0.jar"
Ensure-Jar "slf4j-api-1.7.36.jar" "https://repo1.maven.org/maven2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar"
Ensure-Jar "slf4j-simple-1.7.36.jar" "https://repo1.maven.org/maven2/org/slf4j/slf4j-simple/1.7.36/slf4j-simple-1.7.36.jar"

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

$jars = Get-ChildItem $libDir -Filter *.jar -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
$cp = (@($outDir) + $jars) -join ";"

javac -d $outDir $sources
java --enable-native-access=ALL-UNNAMED -cp $cp com.arstudio.backend.Review2TestSuite
