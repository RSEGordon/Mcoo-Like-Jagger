$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Join-Path $PSScriptRoot '../..')
$jdk = $env:JAVA_HOME
$classes = '.sandbox/probe-classes'
$api = '.sandbox/deps/flymetothemcoo-api-26.69.135+26.2.jar'
$classPath = ".sandbox/lib/*;$api;.sandbox/deps/hiore2.0-26.70.98+26.2.jar;.sandbox/fabric/0.159.0+26.2/*;build/classes/java/main"
New-Item -ItemType Directory -Force $classes | Out-Null
$files = (Get-ChildItem tools/probe/java -Filter '*.java' -Recurse).FullName
& "$jdk/bin/javac.exe" --release 25 -proc:none -encoding UTF-8 -cp $classPath -d $classes $files
if ($LASTEXITCODE -ne 0) { throw 'Probe compilation failed' }
& "$jdk/bin/jar.exe" cf .sandbox/game/mods/aero_lab.jar -C $classes . -C tools/probe/resources .
if ($LASTEXITCODE -ne 0) { throw 'Probe packaging failed' }
$padClasses = '.sandbox/pad-classes'
New-Item -ItemType Directory -Force $padClasses | Out-Null
$extra = (Get-ChildItem tools/probe/pad/java -Filter '*.java' -Recurse).FullName
& "$jdk/bin/javac.exe" --release 25 -proc:none -encoding UTF-8 -cp "$classPath;.sandbox/pad/*;$classes" -d $padClasses $extra
if ($LASTEXITCODE -ne 0) { throw 'Pad test compilation failed' }
& "$jdk/bin/jar.exe" cf .sandbox/aero_lab_pad.jar -C $padClasses . -C tools/probe/pad/resources .
if ($LASTEXITCODE -ne 0) { throw 'Pad test packaging failed' }
