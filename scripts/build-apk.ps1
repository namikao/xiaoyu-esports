# 本地构建 Release APK（Windows）：编译注入器 -> Gradle 打包 -> （可选）装到手机
# 用法：powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 [-ApiBase http://...] [-Check] [-Install] [-SkipInjector]
param(
    [string]$ApiBase = "",
    [switch]$Check,
    [switch]$Install,
    [switch]$SkipInjector
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if (-not $env:JAVA_HOME -or -not (Test-Path $env:JAVA_HOME)) {
    throw "未设置 JAVA_HOME（需要 JDK 21）"
}
$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk -and (Test-Path "local.properties")) {
    $line = Get-Content "local.properties" | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
    if ($line) { $sdk = ($line -replace '^sdk\.dir=', '') -replace '\\:', ':' }
}
if (-not $sdk -or -not (Test-Path $sdk)) {
    throw "找不到 Android SDK：请设置 ANDROID_HOME 或在 local.properties 写 sdk.dir"
}
$env:ANDROID_HOME = $sdk

if (-not $SkipInjector) {
    $ndkVersion = "27.2.12479018"
    $cmakeDir = Join-Path $sdk "cmake\3.22.1\bin"
    $cmake = Join-Path $cmakeDir "cmake.exe"
    $ninja = Join-Path $cmakeDir "ninja.exe"
    $ndk = Join-Path $sdk "ndk\$ndkVersion"
    if (-not (Test-Path $cmake) -or -not (Test-Path $ninja)) { throw "缺少 Android SDK CMake 3.22.1：$cmakeDir" }
    if (-not (Test-Path $ndk)) { throw "缺少 NDK $ndkVersion：$ndk" }
    $build = Join-Path $root "build\injector"
    $toolchain = (Join-Path $ndk "build\cmake\android.toolchain.cmake") -replace '\\', '/'
    & $cmake -S app/src/main/cpp -B $build -G Ninja "-DCMAKE_MAKE_PROGRAM=$($ninja -replace '\\', '/')" "-DCMAKE_TOOLCHAIN_FILE=$toolchain" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DCMAKE_BUILD_TYPE=Release | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "注入器 CMake 配置失败" }
    & $cmake --build $build -j 8 | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "注入器编译失败" }
    $assetDir = Join-Path $root "app\src\main\assets\injector\arm64-v8a"
    New-Item -ItemType Directory -Force $assetDir | Out-Null
    Copy-Item (Join-Path $build "andkittyinjector") $assetDir -Force
}

$gradleArgs = @("--no-daemon")
if ($Check) {
    $gradleArgs += ":app:compileReleaseKotlin"
} else {
    $gradleArgs += ":app:assembleRelease"
    $signFile = Join-Path $root "sign.properties"
    if (-not (Test-Path $signFile)) { throw "缺少 sign.properties（从 sign.example.properties 复制并填好）" }
    $sign = @{}
    Get-Content $signFile | Where-Object { $_ -match '^\s*[^#][^=]*=' } | ForEach-Object {
        $kv = $_ -split '=', 2
        $sign[$kv[0].Trim()] = $kv[1].Trim()
    }
    $ks = $sign["KEYSTORE_FILE"]
    if (-not [IO.Path]::IsPathRooted($ks)) { $ks = Join-Path $root $ks }
    if (-not (Test-Path $ks)) { throw "找不到 keystore：$ks" }
    $gradleArgs += "-PKEYSTORE_FILE=$ks"
    foreach ($p in "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD") {
        if (-not $sign[$p]) { throw "sign.properties 缺少 $p" }
        $gradleArgs += "-P$p=$($sign[$p])"
    }
    if ($ApiBase) { $gradleArgs += "-PxyApiBase=$ApiBase" }
}

& .\gradlew.bat @gradleArgs
if ($LASTEXITCODE -ne 0) { throw "Gradle 构建失败（exit $LASTEXITCODE）" }

if ($Check) {
    Write-Host "编译检查通过"
    exit 0
}

$apk = Get-ChildItem "app\build\outputs\apk\release\*.apk" | Sort-Object LastWriteTime | Select-Object -Last 1
if (-not $apk) { throw "没有找到 APK 产物" }
Write-Host ("APK: {0} ({1:N1} MB)" -f $apk.FullName, ($apk.Length / 1MB))

if ($Install) {
    & adb install -r $apk.FullName
    if ($LASTEXITCODE -ne 0) { throw "adb install 失败（手机是否已连接并开启 USB 调试？）" }
    Write-Host "已安装到手机：$($apk.Name)"
}
