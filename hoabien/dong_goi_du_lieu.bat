@echo off
chcp 65001 >nul
cd /d "%~dp0"
if exist ".venv\Scripts\python.exe" (set PY=.venv\Scripts\python.exe) else (set PY=python)
%PY% hoabien_tu_van.py dong_goi
echo Tai file du_lieu_hoabien.zip len bang Tep cua Colab roi bam Chay tat ca.
pause
