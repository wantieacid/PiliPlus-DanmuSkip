# PiliPlus 弹幕空降

给 [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus) 增加一条识别视频内赞助片段的线索。社区已有标记时优先使用它，缺少标记时，参考多位观众在相近时间发出的指路弹幕。播放器进入该区间后自动跳一次，拖回去仍然可以看。

**感谢 [@bggRGjQaUbCoE](https://github.com/bggRGjQaUbCoE) 和 [PiliPlus 的所有贡献者](https://github.com/bggRGjQaUbCoE/PiliPlus/graphs/contributors)**。播放器、空降助手和片段跳转功能来自他们的开源工作。本项目是非官方扩展，安卓内置版基于 [PiliPlus 2.2.2 开发快照 0295ef0](https://github.com/bggRGjQaUbCoE/PiliPlus/tree/0295ef0aac1c970264092bd21c8a5127e091afc9)。欢迎到[原项目](https://github.com/bggRGjQaUbCoE/PiliPlus)了解和支持作者。

## 下载与使用

[前往 Releases 下载](https://github.com/wantieacid/PiliPlus-DanmuSkip/releases) · [Windows 安装与恢复](Windows/README.md) · [安卓安装与编译](Android/README.md)

| 设备 | 下载文件 | 第一次使用 |
| --- | --- | --- |
| 安卓 7.0+，ARM64 | **PiliPlus-Danmu-ARM64.apk** | 安装后打开「PiliPlus 弹幕空降」。可与原版共存，需单独登录，保留默认服务器即可 |
| Windows 10 / 11 x64 | **PiliSkip-Windows-x64.zip** | 先装 [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus/releases)，完全退出后将解压出的 PiliSkip 文件夹放在 piliplus.exe 旁，从 PiliSkip.exe 进入 |
| 安卓 8.0+，继续用原客户端 | **PiliSkip-Android.apk** | 备用独立助手，需要在原版中配置本机地址。和内置版二选一 |

安卓内置版使用独立签名，包名为 `com.example.piliplus.danmuskip`。只支持可运行 ARM64 安卓 APK 的设备。Windows 助手随播放器完全退出而关闭，没有系统开机启动项。Windows 首次自动配置会备份原设置，详见安装说明。

## 什么时候会跳

以一条实际测试过的视频为例。把社区标记暂时排除后，9 位观众在 **04:12 附近**集中发出指向 **06:00** 的弹幕。播放器从头正常播放，进入估算出的赞助区间才会跳到 06:00。数值 `600` 表示落点，弹幕在视频中出现的时间帮助确定起点。

- 能识别 `705工程`、`空降 7:05`、`七分五秒` 等表达。18 秒内的目标时间相差最多 2 秒才归为一组。指路明确时至少需要两名不同发送者，普通数字需要更多人和不同表述。
- 排除常见价格、年份、型号、刷屏、否定和高能提示。片头 15 秒条件更严格。弹幕推断只接受向前 8 至 180 秒的片段。
- 仅采用同一分 P 的赞助标记。与弹幕推断重叠或间隔不超过 3 秒时优先保留社区片段。片头确有赞助或续播落在广告里时，开始播放就可能跳过。
- 默认每段只跳一次。可在「设置 → 其它设置 → 空降助手 → 赞助/恰饭」改为「手动跳过」。弹幕很少、网络超时或提示太晚时可能漏跳，正常内容也可能被误判。

## 隐私和开销

识别模块按视频查询，不分析音视频，不要求录屏或无障碍权限。关闭弹幕显示不影响公开弹幕查询。请求会将 BV 号和分 P 编号 CID 发给 `bsb.prts.cc` 及其 HTTPS 镜像，从 `comment.bilibili.com` 读取弹幕，必要时通过 `api.bilibili.com` 核实分 P 和时长。服务方能看到请求 IP。识别模块不使用登录 Cookie，不上传推断结果或跳过记录。

Windows 和安卓备用助手仅在本机 `127.0.0.1:38765` 提供只读片段查询，其他本地程序也可访问。安卓内置版通过应用内部接口处理，无需本机服务。结果在内存中缓存 5 分钟。安卓备用助手有前台通知，可手动停止，连续 100 分钟无查询后自动停止。

## 验证范围

Windows 已验证启动、退出、设置备份和恢复，并运行 35 项检测测试。安卓检测逻辑通过 34 项离线测试，加入两组真实弹幕后共 42 项。通过模拟播放器进度验证了开头不误跳、回拖不重复跳，以及切换视频后丢弃旧查询。真实弹幕会随时间变化。尚未在安卓真机验证播放，也未在 Windows 实播中观察命中广告瞬间的跳转。

遇到问题请在[本仓库提交反馈](https://github.com/wantieacid/PiliPlus-DanmuSkip/issues)，注明系统、版本、公开 BV 号、分 P 和误跳时间即可。请勿提交账号、Cookie、个人配置或数据库备份。

## 致谢与许可

- [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus) 提供客户端和空降助手。[原始网络接口](https://github.com/bggRGjQaUbCoE/PiliPlus/blob/0295ef0aac1c970264092bd21c8a5127e091afc9/lib/http/sponsor_block.dart)与[播放进度处理](https://github.com/bggRGjQaUbCoE/PiliPlus/blob/0295ef0aac1c970264092bd21c8a5127e091afc9/lib/pages/sponsor_block/block_mixin.dart)是这次集成的基础。Windows 可选启动器沿用上游图标。
- 也感谢 PiliPlus 原项目致敬的 [guozhigq/pilipala](https://github.com/guozhigq/pilipala) 和 [orz12/PiliPalaX](https://github.com/orz12/PiliPalaX)。
- 感谢 [BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin) 维护者和提交片段的观众。弹幕指路格式参考 [BiliSmartSkip](https://github.com/wzy403/BiliSmartSkip)，感谢分享。
- 本项目采用 [GNU GPL v3](LICENSE)。修改记录见 [CHANGELOG](CHANGELOG.md)。上游版权和第三方许可保留在对应源码及 [Windows 依赖声明](Windows/licenses)中。安卓内置版完整修改源码随同版本 Release 提供。
