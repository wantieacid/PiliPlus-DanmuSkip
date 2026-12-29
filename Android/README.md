# 安卓版

## 两种安装方式

**内置版**适合希望打开就能使用的用户。安装 `PiliPlus-Danmu-ARM64.apk`，从「PiliPlus 弹幕空降」进入。原版仍保留，两个应用的数据目录分开。此版本使用项目自己的签名，无法用上游发布包原地升级。仅支持 ARM64 安卓 7.0 及以上系统，或能安装对应 APK 的鸿蒙设备。

默认开启空降助手，只对「赞助/恰饭」跳过一次，关闭跳过统计。无需辅助功能、悬浮窗或录屏。切换视频时会丢弃上个视频尚未返回的查询。点击片段详情中的记录可查看来源。

如果导入了旧配置，请检查「设置 → 其它设置 → 空降助手」，点名称进入配置，保留服务器 `https://bsb.prts.cc`。改成其他服务器会走原有接口，不再合并弹幕。要停用可关闭空降助手开关。变更后请重新打开视频。

**独立助手**适合希望继续使用上游客户端的用户。需要安卓 8.0 及以上系统。

1. 安装 `PiliSkip-Android.apk`，打开后复制 `http://127.0.0.1:38765`，点「启用并打开 PiliPlus」。
2. 在上游客户端开启「设置 → 其它设置 → 空降助手」，点名称进入配置，记下原服务器，将服务器地址改为复制的地址，末尾不加斜线。关闭跳过统计，选「赞助/恰饭 → 跳过一次」。
3. 以后从助手进入。助手使用本机前台服务。退出客户端后可以从通知或助手停止，连续 100 分钟无查询也会停止。系统后台限制可能影响使用。停用时恢复原服务器地址。

这两种方式都查询 B 站弹幕和社区广告库，具体网络请求见[项目首页](../README.md)。内置版无需独立助手。

## 内置版源码

[上游提交 0295ef0](https://github.com/bggRGjQaUbCoE/PiliPlus/tree/0295ef0aac1c970264092bd21c8a5127e091afc9) 保留原 GPLv3 许可。Release 中的 `PiliPlus-Danmu-source.zip` 已合入修改，解压后直接进入构建步骤。若要从干净的上游源码开始，在本目录执行下列命令，需要 Python 3.10+。

```sh
git clone https://github.com/bggRGjQaUbCoE/PiliPlus.git PiliPlus
git -C PiliPlus checkout --detach 0295ef0aac1c970264092bd21c8a5127e091afc9
python integrate.py PiliPlus
```

只对干净副本执行一次。脚本修改 7 个文件，差异在 [native.patch](embedded/native.patch)。脚本还会复制 [Plugin.java](embedded/Plugin.java)、[Detector.java](core/cn/piliskip/core/Detector.java) 和 [Resolver.java](core/cn/piliskip/core/Resolver.java)。请勿只打 patch 而遗漏这三个文件。

## 构建

参照[上游安卓工作流](https://github.com/bggRGjQaUbCoE/PiliPlus/blob/0295ef0aac1c970264092bd21c8a5127e091afc9/.github/workflows/build.yml)。本次使用 Flutter 3.50.4、JDK 21、Android SDK 36 和 37、Build Tools 36.1.0、NDK r28c、CMake 3.22.1。建议在独立构建环境使用专门的 Flutter Git 副本及 Pub 缓存。上游脚本会重置 Flutter 工作树并修改 SDK 和缓存包，避免使用已有开发环境。

进入解压或修改后的 PiliPlus 目录，设置 `FLUTTER_ROOT` 和 `GITHUB_WORKSPACE` 为专用 Flutter SDK 路径与当前工程根目录，将 Flutter 加入 PATH。使用 PowerShell 7 运行上游脚本。Android 分支默认读取 `~/.pub-cache`，如使用独立 PUB_CACHE，请将该脚本中的 PubCacheDir 对应改为该目录。

```powershell
$env:GITHUB_WORKSPACE = (Get-Location).Path
./lib/scripts/patch.ps1 android
flutter build apk --release --target-platform android-arm64 --android-project-arg dev=1 --no-pub
```

本次构建在本地缓存 pubspec.lock 锁定的 Git 依赖，以本地路径覆盖，并仅取 arm64-v8a 的 MPV 运行库。保留 `dev=1` 才会得到本项目的独立包名。上游部分插件附带其它架构的不完整依赖，可用本目录下的 `python only-arm.py <原APK> <精简APK>` 仅保留 ARM64。之后用 `zipalign -f -P 16 4` 对齐，再使用自己的密钥运行 `apksigner sign`。签名验证使用 `apksigner verify --verbose --print-certs`。签名不同的应用无法原地覆盖安装。

**独立助手**使用本目录中的 app、core、res 和 AndroidManifest.xml。在 Windows PowerShell 7 运行 `./build.ps1 -Sdk <SDK目录> -Jdk <JDK17目录>`，需要 Android SDK 36 和 Build Tools 36.1.0。脚本将在 bin 生成本地密钥和 APK，勿上传密钥或凭据。

## 测试

用 JDK 17 和 [org.json](https://github.com/stleary/JSON-java) 测试，以下示例在 Windows 上从 Android 目录运行。将所用 JSON-java 的 jar 放在本目录，命名为 json.jar。

```powershell
javac -encoding UTF-8 -cp json.jar -d test/classes core/cn/piliskip/core/Detector.java core/cn/piliskip/core/Resolver.java test/CoreTest.java test/Timeline.java
java -cp 'test/classes;json.jar' cn.piliskip.core.CoreTest
```

要复查 42 项，另将两个 [样本一](https://comment.bilibili.com/39097207720.xml) 和 [样本二](https://comment.bilibili.com/38688196002.xml) 的原始响应体保存为两个文件，按顺序把路径传给 CoreTest。在线弹幕会变化，未分发原始弹幕。

在 test 目录运行 `python timeline.py ../PiliPlus`，再运行 `dart timeline.dart intervals.jsonl`。脚本抽取播放器解码和进度回调方法，用跳转记录代替媒体输出。第一条为实际弹幕推断结果，第二条为验证优先级而构造的重叠社区区间。这些测试不覆盖手机系统的实际播放行为。
