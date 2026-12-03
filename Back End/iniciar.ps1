# Script para iniciar HRG Construmet cargando variables de entorno desde .env
$ErrorActionPreference = "Stop"

# Desactivar Modo Edicion Rapida (QuickEdit) para evitar que Windows congele la salida al hacer clic
try {
    $conin = [System.IO.File]::Open("CONIN$", "ReadWrite")
    $h = $conin.SafeFileHandle.DangerousGetHandle()
    $code = @"
using System;
using System.Runtime.InteropServices;
public class WinConsole {
    [DllImport("kernel32.dll")] public static extern bool GetConsoleMode(IntPtr h, out uint m);
    [DllImport("kernel32.dll")] public static extern bool SetConsoleMode(IntPtr h, uint m);
    public static void DisableQuickEdit(IntPtr h) {
        uint m;
        if (GetConsoleMode(h, out m)) {
            SetConsoleMode(h, (m -band -bnot 0x0040u) -bor 0x0080u);
        }
    }
}
"@
    Add-Type -TypeDefinition $code -ErrorAction SilentlyContinue
    [WinConsole]::DisableQuickEdit($h)
    $conin.Close()
} catch {}

$envFile = Join-Path $PSScriptRoot ".env"
if (Test-Path $envFile) {
    Write-Host "Cargando variables de entorno desde .env..." -ForegroundColor Cyan
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $parts = $line.Split("=", 2)
            if ($parts.Length -eq 2) {
                [System.Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1].Trim(), "Process")
            }
        }
    }
} else {
    Write-Warning "No se encontro archivo .env, usando variables por defecto."
}

Write-Host "Iniciando HRG Construmet Backend en puerto $($env:SERVER_PORT)..." -ForegroundColor Green
& "$PSScriptRoot\mvnw.cmd" spring-boot:run