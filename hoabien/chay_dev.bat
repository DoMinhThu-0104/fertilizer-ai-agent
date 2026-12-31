@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist .venv\Scripts\python.exe (
  echo Chua co moi truong .venv, hay bam chay_web.bat mot lan truoc.
  pause
  exit /b 1
)
call .venv\Scripts\activate.bat
set HOABIEN_DEV=1
echo Backend chay o cong 8000, da bat CORS cho http://localhost:5173
echo Mo cua so lenh khac: cd frontend roi chay npm run dev
python hoabien_tu_van.py web
pause
