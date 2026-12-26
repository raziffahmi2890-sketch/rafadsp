@echo off
REM Mengatur prioritas Studio One ke High
wmic process where name="StudioOne.exe" CALL setpriority "high priority"
echo Studio One disetel ke prioritas Tinggi.
pause