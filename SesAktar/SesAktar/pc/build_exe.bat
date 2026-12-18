@echo off
pip install pyaudiowpatch numpy pyinstaller || exit /b 1
if not exist platform-tools (
  powershell -Command "Invoke-WebRequest https://dl.google.com/android/repository/platform-tools-latest-windows.zip -OutFile pt.zip; Expand-Archive pt.zip -DestinationPath . -Force"
)
pyinstaller --onefile --noconsole --name SesAktar --add-data "platform-tools;platform-tools" ses_aktar.py || exit /b 1
echo.
echo Hazir: dist\SesAktar.exe
