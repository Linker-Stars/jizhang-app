#!/bin/bash
# 构建脚本：使用独立 GRADLE_USER_HOME，隔离全局 ~/.gradle/gradle.properties 中的死代理配置
export GRADLE_USER_HOME="$HOME/.gradle-ledger"
cd "$(dirname "$0")"
./gradlew "$@"
