@echo off
cd /d "C:\Users\Administrator\AndroidStudioProjects\rafadsp"
echo Memulai build optimasi pada %date% %time%
.\gradlew.bat assembleDebug --no-daemon -x lint -x test > build_log.txt 2>&1
echo Build selesai pada %date% %time%
