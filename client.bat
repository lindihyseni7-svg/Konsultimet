@echo off
cd /d "%~dp0"
start "KLIENTI" C:\Java\jdk-21.0.12.1\bin\java --module-path C:\JavaFX\javafx-sdk-21.0.12\lib --add-modules javafx.controls -cp out client.ClientApp
