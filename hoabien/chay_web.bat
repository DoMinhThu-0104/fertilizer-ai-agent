@echo off
chcp 65001 >nul
cd /d "%~dp0"
if exist .venv\Scripts\python.exe goto CAI
echo Dang tao moi truong ao .venv ...
set "PY="
for %%v in (311 312 313) do if not defined PY if exist "%LOCALAPPDATA%\Programs\Python\Python%%v\python.exe" set "PY=%LOCALAPPDATA%\Programs\Python\Python%%v\python.exe"
if defined PY ("%PY%" -m venv .venv) else (py -3.11 -m venv .venv 2>nul || py -3 -m venv .venv)
if not exist .venv\Scripts\python.exe (
  echo Khong tim thay Python that tren may. Cai Python 3.11 tu python.org roi chay lai.
  pause
  exit /b 1
)
:CAI
call .venv\Scripts\activate.bat
python -m pip install -r requirements.txt
if errorlevel 1 (
  echo Cai thu vien bi loi, chup man hinh gui lai nhe.
  pause
  exit /b 1
)
python hoabien_tu_van.py web
pause
