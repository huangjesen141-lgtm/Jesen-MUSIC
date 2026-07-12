# 推送 GitHub 前安全检查清单

最后检查方式：`git add -n .` + 源码模式扫描（无硬编码 `sk-` / Cookie）。

## 必须通过

- [x] 无 DeepSeek API Key 硬编码
- [x] 无网易云 `MUSIC_U` / 会话 Cookie 硬编码
- [x] DeepSeek Key：Android Keystore AES-GCM（`SecureAiConfigStore`）
- [x] 登录 Cookie：Android Keystore AES-GCM（`NeteaseSession`）
- [x] 明文 HTTP 关闭（`network_security_config`）
- [x] `allowBackup=false` + 备份排除规则
- [x] `.gitignore` 排除 `local.properties`、APK、dump、密钥库

## 推送前手动确认

```bash
git status
git add -n .
# 不应出现：
#   local.properties
#   *.apk / *.jks / *.keystore
#   根目录 device_*.png / *.xml dump
```

## 用户侧提醒（写在 README）

1. API Key 在 **设置页**自行填写，勿写进代码  
2. Key 泄露请到 DeepSeek 控制台轮换  
3. 公开仓库请自行补充 `LICENSE`
