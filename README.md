# 专注 (FocusFlow) — 纯净免会员极简专注 & 日历自动同步

- 1:1 极简奶白 + 淡紫圆环 + 暖杏色内圆 + 衬线大字体倒计时
- 彻底移除会员付费墙、广告推送与多余 AI 球
- 原生调用 `CalendarContract` + `ContentObserver`，实时读取已同步的谷歌/系统日历日程并自动填入专注页
- 前台保活通知栏倒计时 + 结束震动提醒

## 纯手机云端打包 APK（GitHub Actions）
1. 在手机浏览器登录 GitHub，新建一个空仓库（例如 `FocusFlow`）。
2. 把本压缩包解压后的全部文件上传到仓库根目录（确保 `.github/workflows/build-apk.yml` 在内）。
3. 打开仓库顶部的 **Actions** 页面，等待约 2~3 分钟编译变绿，点进去在底部 **Artifacts** 下载 `FocusFlow-APK` 解压安装即可。
