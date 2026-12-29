import pathlib, shutil, sys, difflib
base=pathlib.Path(__file__).resolve().parent
project=pathlib.Path(sys.argv[1]).resolve()
patch=[]
def apply(name, pairs):
    file=project/name
    orig=file.read_text(encoding="utf-8")
    data=orig
    for a,b in pairs:
        if data.count(a)!=1: raise ValueError((name,a,data.count(a)))
        data=data.replace(a,b)
    file.write_text(data,encoding="utf-8",newline="\n")
    patch.extend(difflib.unified_diff(orig.splitlines(True),data.splitlines(True),"a/"+name,"b/"+name))
apply("android/app/src/main/kotlin/com/example/piliplus/MainActivity.kt", [
    ("class MainActivity : AudioServiceActivity() {", """class MainActivity : AudioServiceActivity() {
    override fun configureFlutterEngine(engine: io.flutter.embedding.engine.FlutterEngine) {
        super.configureFlutterEngine(engine)
        cn.piliskip.core.Plugin.attach(engine)
    }
""")])
apply("lib/http/sponsor_block.dart", [
    ("import 'dart:convert' show jsonEncode;", """import 'dart:convert' show jsonEncode, jsonDecode;
import 'dart:io' show Platform;
import 'package:flutter/services.dart' show MethodChannel;"""),
    ("""    final res = await _get(
      SponsorBlockApi.skipSegments,""", """    if (Platform.isAndroid && _blockServer == SponsorBlockApi.server) {
      try {
        const channel = MethodChannel('cn.piliskip/resolve');
        final data = await channel.invokeMethod<String>('resolve', {
          'bv': bvid, 'cid': cid.toString(),
        }).timeout(const Duration(seconds: 8));
        final list = jsonDecode(data ?? '[]') as List;
        return Success(list.map((e) => SegmentItemModel.fromJson(e)).toList());
      } catch (_) {
        // If the Android bridge is unavailable, use the original API.
      }
    }
    final res = await _get(
      SponsorBlockApi.skipSegments,""")])
apply("lib/utils/storage_pref.dart", [
    ("SettingBoxKey.enableSponsorBlock, defaultValue: false", "SettingBoxKey.enableSponsorBlock, defaultValue: Platform.isAndroid"),
    ("SettingBoxKey.blockTrack, defaultValue: !kDebugMode", "SettingBoxKey.blockTrack, defaultValue: !Platform.isAndroid && !kDebugMode"),
    ("Pair(first: i, second: SkipType.skipOnce)", "Pair(first: i, second: Platform.isAndroid && i != SegmentType.sponsor ? SkipType.disable : SkipType.skipOnce)")])
apply("lib/pages/setting/models/extra_settings.dart",[
    ("defaultVal: false,\n      setKey: SettingBoxKey.enableSponsorBlock,", "defaultVal: Pref.enableSponsorBlock,\n      setKey: SettingBoxKey.enableSponsorBlock,"),
    ("title: '空降助手',\n      subtitle: '点击配置',", "title: '空降助手',\n      subtitle: '默认服务器下自动合并弹幕与社区赞助标记',")])
apply("lib/pages/sponsor_block/block_mixin.dart",[
    ('  int? _lastBlockPos;', '  int? _lastBlockPos;\n  int _blockGeneration = 0;'),
    ('    final result = await SponsorBlock.getSkipSegments(bvid: bvid, cid: cid);', '    final generation = _blockGeneration;\n    final result = await SponsorBlock.getSkipSegments(bvid: bvid, cid: cid);\n    if (isClosed || generation != _blockGeneration) return;'),
    ('      await player?.stream.buffer.first;\n      if (isClosed) return;', '      final generation = _blockGeneration;\n      await player?.stream.buffer.first;\n      if (isClosed || generation != _blockGeneration) return;'),
    ('  void resetBlock() {\n    cancelBlockListener();', '  void resetBlock() {\n    _blockGeneration++;\n    cancelBlockListener();'),

    ('  void _showVoteDialog(SegmentModel segment) {', "  void _showVoteDialog(SegmentModel segment) {\n    if (segment.uuid.startsWith('danmu-')) {\n      _showBlockToast('来自多人弹幕指路，开始时间按弹幕出现位置估算');\n      return;\n    }\n    if (segment.uuid.startsWith('community-')) {\n      _showBlockToast('来自空降助手社区，本地合并的片段不支持投票');\n      return;\n    }"),
    ("if (isBlock && Pref.blockTrack) {","if (isBlock && Pref.blockTrack && !item.uuid.startsWith('danmu-') && !item.uuid.startsWith('community-')) {")])
apply("android/build.gradle.kts",[('project.extensions.getByName("android") as com.android.build.gradle.BaseExtension', 'project.extensions.getByName("android") as com.android.build.gradle.BaseExtension\n            androidExtension.buildToolsVersion = "36.1.0"')])
apply("android/app/build.gradle.kts",[
    ('applicationIdSuffix = ".dev"', 'applicationIdSuffix = ".danmuskip"'),('"PiliPlus dev"', '"PiliPlus 弹幕空降"')])
dest=project/"android/app/src/main/java/cn/piliskip/core"
dest.mkdir(exist_ok=True,parents=True)
for src in [base/"embedded/Plugin.java",base/"core/cn/piliskip/core/Detector.java",base/"core/cn/piliskip/core/Resolver.java"]:
    shutil.copy2(src,dest/src.name)
(base/"embedded/native.patch").write_text(''.join(patch),encoding='utf-8',newline='\n')
