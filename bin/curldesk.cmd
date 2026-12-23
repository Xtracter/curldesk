@echo off
setlocal
set "ROOT=%~dp0.."
set "JAR=%ROOT%\target\curldesk-0.1.2-all.jar"
if not exist "%JAR%" (
    echo Build CurlDesk first: mvn clean package 1>&2
    exit /b 1
)
set "JAVA=java"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
"%JAVA%" -jar "%JAR%" %*
exit /b %ERRORLEVEL%
