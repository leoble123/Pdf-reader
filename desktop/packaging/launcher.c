/*
 * Lumen.exe: starts the bundled Java runtime with Lumen's jar, passing along any files it was
 * given (double-clicked, "Open with", or dropped on the icon). No console window.
 */
#include <windows.h>
#include <wchar.h>

int WINAPI wWinMain(HINSTANCE inst, HINSTANCE prev, PWSTR args, int show) {
    (void)inst; (void)prev; (void)show;
    static wchar_t dir[MAX_PATH];
    static wchar_t line[32768];
    DWORD n = GetModuleFileNameW(NULL, dir, MAX_PATH);
    if (n == 0 || n >= MAX_PATH) return 1;
    wchar_t *slash = wcsrchr(dir, L'\\');
    if (slash) *slash = 0;

    _snwprintf(line, 32767,
        L"\"%ls\\runtime\\bin\\javaw.exe\" -Xss4m -XX:+UseG1GC -Dsun.java2d.uiScale.enabled=true "
        L"-jar \"%ls\\app\\lumen.jar\" %ls",
        dir, dir, args ? args : L"");
    line[32767] = 0;

    STARTUPINFOW si;
    PROCESS_INFORMATION pi;
    ZeroMemory(&si, sizeof si);
    si.cb = sizeof si;
    ZeroMemory(&pi, sizeof pi);
    if (!CreateProcessW(NULL, line, NULL, NULL, FALSE, 0, NULL, dir, &si, &pi)) {
        MessageBoxW(NULL,
            L"Lumen couldn't start. Keep Lumen.exe together with its \"app\" and \"runtime\" folders.",
            L"Lumen", MB_ICONERROR | MB_OK);
        return 1;
    }
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return 0;
}
