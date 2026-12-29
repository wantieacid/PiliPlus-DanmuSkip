# PiliSkip · Windows x64

这是给 [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus) 配套的非官方启动助手。感谢原作者 [@bggRGjQaUbCoE](https://github.com/bggRGjQaUbCoE) 和所有贡献者提供播放器及空降助手接口，也感谢 [BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin) 的维护者与标记社区。弹幕指路格式参考 [BiliSmartSkip](https://github.com/wzy403/BiliSmartSkip)。

## 安装

1. 适用环境为 Windows 10/11 x64 和 PiliPlus 2.2.2 桌面版。先从上游安装、打开一次并完全退出 PiliPlus，包括托盘。建议使用当前用户可写的独立目录。请勿将本包覆盖到已经修改过启动入口的安装目录里。
2. 解压 PiliSkip-Windows-x64.zip，把整个 PiliSkip 文件夹放在 piliplus.exe 旁边。确认路径形如「PiliPlus-Win\PiliSkip\PiliSkip.exe」。
3. 双击 PiliSkip.exe。首次运行会通过 Windows PowerShell 5.1 备份设置并修改四项空降偏好，再打开原版播放器。以后请从 **PiliSkip.exe** 进入，可给它建桌面快捷方式。原来的 piliplus.exe 不会被替换，直接点它不会加载助手。
4. 退出播放器后助手随之结束。若关窗口后仍在托盘，需从托盘退出。助手没有添加开机自启，也没有注册系统服务。

## 可选 · 从原入口启动

仅适用于 **PiliPlus Windows 2.2.2+5726**，原版 piliplus.exe 的 SHA-256 须为 `53B43EF086190134328DDD3DC3AEE1FB72109F8469E5C771F55A42A10BA3FB24`。只想使用独立入口时请跳过本节。

1. 先用上面的独立方式完成一次启动，保留本包默认的四项空降设置，再彻底退出播放器。
2. 双击 PiliSkip 里的「启用原入口联动.cmd」。该步骤需 Windows PowerShell 可运行本包脚本。它校验主程序、助手、配置脚本、启动器及当前四项空降设置，再将原版保留为 PiliPlus.Original.exe，在 piliplus.exe 的位置放入启动器。以后点原有的 piliplus.exe 即可启动助手和播放器。请保留目录结构。
3. **先撤销联动，再升级播放器、升级助手或恢复设置。** 完全退出后双击「撤销原入口联动.cmd」，原版会回到 piliplus.exe，此后可继续用独立助手。要完全停用，按下文恢复空降设置。
4. 已有备份、文件有变或版本不符时，脚本会拒绝替换。请勿删除备份或强制覆盖。已用其它联动工具的安装，请先通过该工具还原。若已覆盖升级，请将旧目录完整保留，并使用独立新目录安装上游版本。

## 查询及跳转

空降助手通过 127.0.0.1:38765 在本机查询片段。社区查询会把 BV 号和分 P 编号 CID 发送给 bsb.prts.cc 及其 HTTPS 镜像。助手也会向 comment.bilibili.com 读取公开弹幕，必要时向 api.bilibili.com 核实分 P 和时长。查询不使用登录 Cookie，不提交投票或跳过记录。自动配置会开启空降助手、设置本机服务器、关闭跳过统计，并只启用「赞助/恰饭 → 跳过一次」。同一台电脑的其它本地进程也能访问本机查询接口，接口仅支持只读查询。

先找社区赞助标记，再用多名观众在相近时间发出的指路弹幕补充。比如多人在 4 分 12 秒附近指向「600」，估计终点为 6 分整。播放器进入区间才会跳，回拖可补看。网络故障、弹幕不足会漏跳，普通内容也可能被误判。可改为手动跳过。

## 恢复与排查

- **自动配置过的用户**先彻底退出播放器，再双击「恢复原设置.cmd」。恢复成功后从原版 piliplus.exe 打开。重新使用时先退出，再运行「重新启用.cmd」和 PiliSkip.exe。恢复只写回这四项偏好。初始备份位于 %APPDATA%\com.example\piliplus\hive\setting.hive.pili-dm-original.bak，恢复后转为带日期的备份。请勿公开这些文件。
- **如需自行设置或 PowerShell 脚本无法运行**，可在第一次自动配置前运行「使用手动配置.cmd」，再打开 PiliSkip.exe。进入「设置 → 其它设置 → 空降助手」，打开开关，点名称进入配置。记下原有设置，把服务器改为 http://127.0.0.1:38765 ，末尾不加斜线。关闭跳过统计，将「赞助/恰饭」设为「跳过一次」，禁用其它分类，重新打开视频。手动模式不会备份，请自行恢复原有偏好。无需修改系统脚本策略。
- 如果提示端口被占用，检查残留的助手进程或其它占用 38765 的程序。只在播放器运行时监听本机，首次配置时还需能写入助手目录。若用了代理，请让回环地址直连。
- 该版本只验证了 2.2.2 的设置结构。其它版本优先手动配置。遇到设置校验错误，请勿强行改写设置或删除数据库。

## 源码与许可

助手使用 GPLv3，许可证见 LICENSE-PiliPlus.txt，依赖声明在 licenses 文件夹。使用 MSYS2 UCRT64 的 GCC、jsoncpp、zlib 和 windres，在仓库的 Windows 目录下运行 build.cmd。把生成的 payload 文件夹复制到播放器目录，命名为 PiliSkip 即可。Launcher/PiliSkipLauncher.exe 用于可选联动，切勿手动覆盖原版。可选联动脚本校验发布版的文件指纹，本地自行编译时请使用独立入口。图标来自 PiliPlus 源码。检测测试可在 src 目录下用 g++ -std=c++17 -O2 -finput-charset=UTF-8 -static test_detect.cpp -o test_detect.exe 编译并执行。
