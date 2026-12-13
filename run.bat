@echo off
cd /d "%~dp0"
set JAVA_HOME=C:\Program Files\Java\jdk-25.0.2
call mvnw.cmd -pl javademy-client javafx:run
pause
