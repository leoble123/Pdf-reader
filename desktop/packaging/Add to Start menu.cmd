@echo off
rem Adds Lumen to the Start menu and desktop, and to "Open with" for the files it reads.
setlocal
set "LUMEN=%~dp0Lumen.exe"
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$s = New-Object -ComObject WScript.Shell;" ^
  "foreach ($d in @([Environment]::GetFolderPath('Programs'), [Environment]::GetFolderPath('Desktop'))) {" ^
  "  $l = $s.CreateShortcut((Join-Path $d 'Lumen.lnk')); $l.TargetPath = $env:LUMEN;" ^
  "  $l.WorkingDirectory = Split-Path $env:LUMEN; $l.IconLocation = $env:LUMEN + ',0'; $l.Save() }"
set "KEY=HKCU\Software\Classes\Applications\Lumen.exe"
reg add "%KEY%\shell\open\command" /ve /d "\"%LUMEN%\" \"%%1\"" /f >nul
for %%e in (.pdf .docx .pptx .odt .epub .xlsx .csv .tsv .md .txt .json .xml .html .png .jpg .jpeg .webp .gif .bmp .svg) do reg add "%KEY%\SupportedTypes" /v %%e /d "" /f >nul
echo Lumen is now in your Start menu and on your desktop, and in "Open with" for PDFs, documents and pictures.
pause
