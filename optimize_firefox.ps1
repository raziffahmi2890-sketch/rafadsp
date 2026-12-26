# Jalur preferensi Firefox
$firefoxProfilePath = "$env:APPDATA\Mozilla\Firefox\Profiles"
$profile = Get-ChildItem -Path $firefoxProfilePath -Filter "*.default*" | Select-Object -First 1

if ($profile) {
    $prefsFile = "$($profile.FullName)\prefs.js"
    
    # Menambahkan/Mengubah konfigurasi agar lebih ringan
    $configs = @(
        'user_pref("browser.tabs.unloadOnLowMemory", true);',
        'user_pref("browser.cache.disk.enable", false);',
        'user_pref("browser.sessionhistory.max_entries", 10);',
        'user_pref("config.trim_on_minimize", true);',
        'user_pref("dom.ipc.processCount", 2);'
    )
    
    foreach ($config in $configs) {
        Add-Content -Path $prefsFile -Value $config
    }
    Write-Host "Konfigurasi Firefox berhasil dioptimasi."
} else {
    Write-Host "Profil Firefox tidak ditemukan."
}