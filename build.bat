@echo off
rem Builds the emulator on Windows without an IDE. Result: out\emuSimpleRisc.jar
cd /d "%~dp0"
if exist out\classes rmdir /s /q out\classes
mkdir out\classes
dir /s /b src\*.java > out\sources.txt
javac -nowarn -encoding UTF-8 -d out\classes @out\sources.txt || exit /b 1
mkdir out\classes\simplerisc\examples
copy /y src\simplerisc\examples\* out\classes\simplerisc\examples\ > nul
jar cfe out\emuSimpleRisc.jar Main -C out\classes .
echo Built out\emuSimpleRisc.jar
