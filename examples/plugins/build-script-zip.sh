#!/bin/sh
# 打包示例脚本插件：sh examples/plugins/build-script-zip.sh
cd "$(dirname "$0")/demo-script" && zip -q -X ../demo-script.zip plugin.json main.js && echo "已生成 examples/plugins/demo-script.zip"
