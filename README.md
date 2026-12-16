# cola-phone-optimizer

为 Redmi K80 Pro（HyperOS 4 / Android 17，KernelSU root）做的手机优化工具。

## 功能
- 仪表盘：内存、存储、电池温度/电量、运行进程数、root 状态
- 一键加速：root 强停后台第三方 App，保留白名单（微信、v2rayNG、输入法、电话短信、系统核心默认保护）
- 省电模式：刷新率 60/120Hz 切换、限制后台运行（appops）、自启动管理入口
- 缓存清理：先扫描显示可清大小，确认后只清 App 缓存、外部缓存、临时文件和日志；绝不删除照片、聊天记录和用户文件
- 进程列表：每个进程内存占用，强停、冻结/解冻
- 白名单管理：勾选永不清理的 App

所有破坏性操作都有二次确认。root 申请失败时降级为只读仪表盘并提示。

## 在 GitHub 编译（没电脑也能用）
1. 打开仓库的 Actions 标签页
2. 点左侧 Build APK，再点 Run workflow（push 到 main 也会自动编译）
3. 等绿色对勾，点进这次运行，底部 Artifacts 下载 cola-phone-optimizer-debug-apk
4. 解压得到 app-debug.apk，传到手机安装，首次打开在 KernelSU 里授予 root

## 本地编译
```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```
