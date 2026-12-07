@echo off
setlocal
set "APP_HOME=%~dp0"
set "WRAPPER_JAR=%APP_HOME%gradle\wrapper\gradle-wrapper.jar"

if not exist "%WRAPPER_JAR%" (
  echo Gradle wrapper bootstrap JAR is missing. Downloading the official Gradle wrapper launcher...
  powershell.exe -NoProfile -ExecutionPolicy Bypass -Command "& { $u='https://services.gradle.org/distributions/gradle-9.6.1-wrapper.jar'; $d=Join-Path $env:TEMP 'documentvault-gradle-wrapper.jar'; Invoke-WebRequest -UseBasicParsing -Uri $u -OutFile $d; Move-Item -Force $d '%WRAPPER_JAR%' }"
  if errorlevel 1 (
    echo Failed to download gradle-wrapper.jar. Check your internet connection.
    exit /b 1
  )
)

set "JAVA_EXE=java.exe"
if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"

"%JAVA_EXE%" -Dorg.gradle.appname=gradlew -classpath "%WRAPPER_JAR%" org.gradle.wrapper.GradleWrapperMain %*
set EXIT_CODE=%ERRORLEVEL%
endlocal & exit /b %EXIT_CODE%
