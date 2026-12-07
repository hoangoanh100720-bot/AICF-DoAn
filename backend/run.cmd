@echo off
rem ============================================================================
rem  Chay backend (REST API cho app Android) tai http://localhost:8090
rem  Can JDK 21 tro len. Lan dau Maven tai thu vien mat 1-3 phut.
rem  Khoa AI (tuy chon): set GEMINI_API_KEY=...
rem ============================================================================
setlocal
cd /d "%~dp0"

rem Uu tien JDK 21 neu co (JDK moi hon van chay duoc vi pom da khai bao Lombok)
if exist "C:\Program Files\Java\jdk-21.0.11\bin\java.exe" set "JAVA_HOME=C:\Program Files\Java\jdk-21.0.11"

rem clean: xoa class cu cua file da xoa (vd ClaudeProvider) de khong bi 2 bean trung khi khoi dong
call "%~dp0mvnw.cmd" -B clean spring-boot:run
endlocal
