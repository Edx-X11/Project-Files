@echo off
rem RBI Archive launcher (Windows). Finishes a waiting update, then runs rbi.jar.
rem Put this file and rbi.jar in the same folder, and that folder on your PATH.
setlocal
set "JAR=%~dp0rbi.jar"
if exist "%JAR%.next" move /y "%JAR%.next" "%JAR%" >nul
where java >nul 2>nul || (echo rbi needs Java 21 or newer: https://adoptium.net/ 1>&2 & exit /b 1)
java %RBI_JAVA_OPTS% -jar "%JAR%" %*
exit /b %ERRORLEVEL%
