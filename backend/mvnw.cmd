@echo off
setlocal
set "MAVEN_VERSION=3.9.9"
set "DIST_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-%MAVEN_VERSION%"
set "MVN_CMD=%DIST_DIR%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd"

where mvn >nul 2>nul
if %ERRORLEVEL%==0 (
  mvn %*
  exit /b %ERRORLEVEL%
)

if not exist "%MVN_CMD%" (
  echo Downloading Apache Maven %MAVEN_VERSION%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; New-Item -ItemType Directory -Force -Path $env:DIST_DIR | Out-Null; $z = Join-Path $env:DIST_DIR 'maven.zip'; Invoke-WebRequest -Uri 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip' -OutFile $z -UseBasicParsing; Expand-Archive -Path $z -DestinationPath $env:DIST_DIR -Force; Remove-Item $z -Force"
  if %ERRORLEVEL% NEQ 0 (
    echo Failed to download Maven %MAVEN_VERSION%.
    exit /b 1
  )
)

call "%MVN_CMD%" %*
exit /b %ERRORLEVEL%
