# Rebuild the optional English TTS runtime for Android. Model downloads are separate.
[CmdletBinding()]
param(
    [string] $Ndk = (Join-Path $PSScriptRoot '.local/sdk/ndk/28.2.13676358'),
    [string] $Source = (Join-Path $PSScriptRoot '.local/xn-ptts')
)

$ErrorActionPreference = 'Stop'
$revision = '0fbffa0444ec0b55190dc26397d476887fa16227'
$bin = (Resolve-Path (Join-Path $Ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin')).Path
if (!(Test-Path -LiteralPath $Source)) {
    git init $Source
    if ($LASTEXITCODE) { throw 'Cannot initialize xn-ptts' }
    git -C $Source fetch --depth 1 https://github.com/gradium-ai/xn-ptts.git $revision
    if ($LASTEXITCODE) { throw 'Cannot fetch xn-ptts' }
    git -C $Source checkout --detach $revision
    if ($LASTEXITCODE) { throw 'Cannot check out pinned source' }
}
if ((git -C $Source rev-parse HEAD) -ne $revision -or (git -C $Source status --porcelain --untracked-files=no)) {
    throw "Use a clean xn-ptts checkout at $revision"
}
rustup target add aarch64-linux-android
if ($LASTEXITCODE) { throw 'Android Rust target unavailable' }

$toolchain = @{
    CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = "$bin/clang.exe"
    CC_aarch64_linux_android = "$bin/clang.exe"
    AR_aarch64_linux_android = "$bin/llvm-ar.exe"
    CFLAGS_aarch64_linux_android = '--target=aarch64-linux-android28'
    CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS = '-C target-cpu=generic -C strip=symbols -C link-arg=--target=aarch64-linux-android28 -C link-arg=-Wl,-z,max-page-size=16384'
    CARGO_PROFILE_RELEASE_CODEGEN_UNITS = '8'
    CARGO_TARGET_DIR = $null
    CARGO_HTTP_MULTIPLEXING = 'false'
    RUSTFLAGS = $null
    CARGO_ENCODED_RUSTFLAGS = $null
}
$original = @{}
Push-Location -LiteralPath $Source
try {
    foreach ($key in $toolchain.Keys) {
        $original[$key] = [Environment]::GetEnvironmentVariable($key)
        if ($null -eq $toolchain[$key]) {
            Remove-Item -LiteralPath "Env:$key" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($key, $toolchain[$key])
        }
    }
    cargo build --locked --target aarch64-linux-android --release -p ptts-ffi -j 6
    if ($LASTEXITCODE) { throw 'Building Phonon failed' }
    $dest = Join-Path $PSScriptRoot 'app/src/main'
    Copy-Item -LiteralPath 'target/aarch64-linux-android/release/libptts_ffi.so' -Destination "$dest/jniLibs/arm64-v8a/"
    Copy-Item -LiteralPath 'ptts-ffi/include/ptts.h' -Destination "$dest/cpp/ptts.h"
    Copy-Item -LiteralPath 'LICENSE-MIT' -Destination "$dest/assets/Phonon-MIT.txt"
    Get-FileHash -LiteralPath "$dest/jniLibs/arm64-v8a/libptts_ffi.so"
} finally {
    foreach ($key in $original.Keys) {
        if ($null -eq $original[$key]) {
            Remove-Item -LiteralPath "Env:$key" -ErrorAction SilentlyContinue
        } else {
            [Environment]::SetEnvironmentVariable($key, $original[$key])
        }
    }
    Pop-Location
}
