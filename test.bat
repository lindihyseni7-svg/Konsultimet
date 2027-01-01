@echo off
cd /d "%~dp0"
echo (Serveri duhet te jete i ndezur - nise me start.bat)
C:\Java\jdk-21.0.12.1\bin\java -cp "out;lib\*" loadtest.LoadTest
pause
