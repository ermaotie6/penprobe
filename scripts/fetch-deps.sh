#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .build
cd .build
m=https://repo.maven.apache.org/maven2
g=https://dl.google.com/dl/android/maven2/com/android/tools
curl_flags=(-fsSL --retry 2 --max-time 240)
if curl --version | grep -q Schannel; then curl_flags+=(--ssl-revoke-best-effort); fi
fetch(){
 local name=$1 url=$2 hash=$3
 if ! printf '%s  %s\n' "$hash" "$name" | sha256sum -c --status 2>/dev/null; then
  curl "${curl_flags[@]}" "$url" -o "$name.part"
  printf '%s  %s\n' "$hash" "$name.part" | sha256sum -c
  mv "$name.part" "$name"
 fi
}
fetch ecj.jar "$m/org/eclipse/jdt/ecj/3.38.0/ecj-3.38.0.jar" 97c566b120009c203a2fc8b291f4a9adbc171cf1ccb70f06f6b4e1828c00ce8e
fetch r8.jar "$g/r8/8.7.18/r8-8.7.18.jar" 58366f77067207c39a17d469de7b05701d2877212a9c55201bcb0af43e59e903
fetch sign.jar "$g/build/apksig/8.7.3/apksig-8.7.3.jar" c070ed1394629d74641aa0906f60b2ffa1ee77e6366a1f93437f59717b1aeb89
base="$m/dev/rikka/shizuku"
fetch api.aar "$base/api/13.1.5/api-13.1.5.aar" 4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b
fetch shared.aar "$base/shared/13.1.5/shared-13.1.5.aar" 4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635
fetch provider.aar "$base/provider/13.1.5/provider-13.1.5.aar" b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3
fetch aidl.aar "$base/aidl/13.1.5/aidl-13.1.5.aar" 33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963
