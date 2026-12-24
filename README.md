# Voilet Pan (紫罗兰网盘)

基于 **Jetpack Compose + Material 3 (Material You)** 开发的百度网盘第三方 Android 客户端，协议层参考 [purepan](https://github.com/d4go/purepan) 与 [BaiduPCS-Rust](https://github.com/komorebiCarry/BaiduPCS-Rust) 实现。

## 功能特性

- **Material 3 / Material You 界面**：支持 Android 12+ 动态取色（Dynamic Color）、Edge-to-Edge 全面屏、深浅色与跟随系统主题切换。
- **双模式登录**：
  - 内置 WebView 登录百度账号，自动拦截并提取 `BDUSS` / `STOKEN`。
  - 支持手动粘贴 `BDUSS` 或完整 `Cookie` 字符串。
  - 凭证通过 Android `EncryptedSharedPreferences` 加密存储。
- **网盘文件管理**：
  - 面包屑路径导航、下拉刷新、列表/网格视图切换、按名称/时间/大小排序。
  - 分类筛选（全部 / 图片 / 视频 / 文档 / 音频 / 应用与其他）与全局递归搜索。
  - 图片/视频缩略图预览（Coil）。
  - 单选底部操作菜单与长按多选：新建文件夹、重命名、移动、复制、删除、查看文件详情（含 FS ID 与 MD5）。
- **传输管理（下载 / 上传）**：
  - 基于 `LocateSign` + PCS `locatedownload` 获取直链，支持自定义客户端 User-Agent 与断点续传（HTTP Range），下载文件保存至系统 `Downloads/VoiletPan`。
  - 支持文件多选上传：自动计算 4MB 分片 MD5、支持 `precreate` 秒传及 `superfile2` 分片上传。
  - 支持并发任务数调节、暂停 / 继续 / 取消 / 重试。

## 本地构建

需要 JDK 17 与 Android SDK（API 35）：

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
```

## GitHub Actions 自动发布 Release 与 Gitea Push Mirror 防删除保护

由于 Gitea 的 Push Mirror 默认会清理目标 GitHub 仓库中 Gitea 不存在的 Tag，若 GitHub Actions 直接在 GitHub 创建 Tag，下次 Push Mirror 同步时可能会删除该 Tag，导致 GitHub Release 变为 untagged / draft。

本仓库的 `.github/workflows/release.yml` 已内置多层防护机制：

### 方案 A（推荐，全自动）：配置 `GITEA_TOKEN` 反向同步 Tag
在 GitHub 仓库 **Settings -> Secrets and variables -> Actions** 中添加：
- Secret `GITEA_TOKEN`：在你的 Gitea 个人设置 -> 应用 -> 生成一个具有仓库写权限的 Access Token。
- （可选）Variable `GITEA_REPO_URL`：默认为 `https://git.linuxacme.com/liyepan/voilet-pan-baidu.git`。
- （可选）Variable `GITEA_USERNAME`：默认为 `liyepan`。

每次向 `main` 推送代码时，GitHub Actions 构建完成后会先将新 Tag（`v<versionName>-<short_sha>`）推送回 Gitea，再发布 GitHub Release。因为 Gitea 已拥有该 Tag，Push Mirror 永远不会删除它。

### 方案 B（推荐叠加，1 分钟永久防删）：在 GitHub 开启 Tag 防删除规则
在 GitHub 仓库 **Settings -> Rules -> Rulesets -> New ruleset -> New tag ruleset**：
1. **Enforcement status** 设为 `Active`
2. **Target tags** 添加匹配规则 `v*`
3. 勾选 **Restrict deletions**（禁止删除匹配的 Tag）
4. 保存即可。这样即使 Gitea Push Mirror 尝试删除 GitHub 上的 `v*` Tag，也会被 GitHub 拒绝，所有 Release 永久保留。

### 方案 C（从 Gitea 触发正式版）
直接在 Gitea 仓库创建并推送 `v*` 标签（例如 `v1.0.0`），Gitea Push Mirror 将其同步至 GitHub 后，Workflow 自动构建并发布正式版 Release。

### 可选：配置正式签名密钥
在 GitHub Secrets 中配置以下 4 项后，Release APK 将自动使用正式密钥签名（未配置时会自动回退为 Debug 签名，保证首次构建即成功）：
- `KEYSTORE_BASE64`（`base64 -w0 release.keystore`）
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`
