#!/bin/bash
set -e

# 切到脚本所在目录
cd "$(dirname "$0")" || exit 1

icon="$1"
iconset="AppIcon.iconset"
output="AppIcon.icns"

if [ -z "$icon" ]; then
  echo "用法: $0 <1024x1024 png文件>"
  exit 1
fi

if [ ! -f "$icon" ]; then
  echo "文件不存在: $icon"
  exit 1
fi

# 清理旧文件
rm -rf "$iconset"
rm -f "$output"

mkdir -p "$iconset"

sips -z 16 16     "$icon" --out "$iconset/icon_16x16.png" >/dev/null
sips -z 32 32     "$icon" --out "$iconset/icon_16x16@2x.png" >/dev/null
sips -z 32 32     "$icon" --out "$iconset/icon_32x32.png" >/dev/null
sips -z 64 64     "$icon" --out "$iconset/icon_32x32@2x.png" >/dev/null
sips -z 128 128   "$icon" --out "$iconset/icon_128x128.png" >/dev/null
sips -z 256 256   "$icon" --out "$iconset/icon_128x128@2x.png" >/dev/null
sips -z 256 256   "$icon" --out "$iconset/icon_256x256.png" >/dev/null
sips -z 512 512   "$icon" --out "$iconset/icon_256x256@2x.png" >/dev/null
sips -z 512 512   "$icon" --out "$iconset/icon_512x512.png" >/dev/null
sips -z 1024 1024 "$icon" --out "$iconset/icon_512x512@2x.png" >/dev/null

iconutil -c icns "$iconset"

echo "生成成功: $output"