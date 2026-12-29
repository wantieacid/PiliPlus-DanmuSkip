"""Extract actual player callback, seek, and decoder, replacing UI and media output with a seek recorder."""
from pathlib import Path
import sys
lib=Path(sys.argv[1])/"lib"
def read(path):return (lib/path).read_text(encoding="utf8")
mix=read("pages/sponsor_block/block_mixin.dart")
model=read("models_new/sponsor_block/segment_item.dart")
def span(s,a,b):return s[s.index(a):s.index(b,s.index(a))]
src="""import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;
enum SkipType {alwaysSkip,skipOnce,skipManually,showOnly,disable}
class SegmentModel implements Comparable<SegmentModel> {
 final (int,int) segment;
 final skipType=SkipType.skipOnce;
 bool hasSkipped=false;
 final segmentType=(shortTitle:'赞助',);
 SegmentModel(this.segment);
 int compareTo(SegmentModel other)=>segment.$1.compareTo(other.segment.$1);
}
const kDebugMode=false;
void debugPrint(String s)=>throw s;
"""+span(model,'class SegmentItemModel','  factory SegmentItemModel.fromPgcJson')+"""
}
class Success<T> {final T response;Success(this.response);}
class Error {int code=400;void toast()=>throw 'unexpected';}
class SponsorBlock {
 static final jobs=<int,Completer<Object>>{};
 static Future<Object> getSkipSegments({required String bvid,required int cid}) async =>
     (jobs[cid]=Completer<Object>()).future;
}
class Playback {
 int _blockGeneration=0;
 bool isClosed=false;
 dynamic videoLabel;
 final segmentProgressList=[];
 void cancelBlockListener(){}
 final accepted=<String>[];
 void handleSBData(List<SegmentItemModel> rows)=>accepted.add(rows.single.uuid);
"""+span(mix,'  Future<void> querySponsorBlock','  Future<void> initSkip')+span(mix,'  void resetBlock()','  Duration? getFirstSegment')+"""
 int? _lastBlockPos;
 final List<SegmentModel> _segmentList=[];
 final List<int> seeks=[];
 void onAddItem(dynamic _) => throw 'manual';
 void _skipToast(dynamic _) {}
 void _showBlockToast(String _) {}
 Future<void> onSeek(Duration d) async {seeks.add(d.inMilliseconds);}
"""+span(mix,'  void _onPosChanged','  void handleSBData')+span(mix,'  Future<void> onSkip','  void _showBlockToast')+span(mix,'  Duration? getFirstSegment','  @override')+"""
}
Future<void> main(List<String> args) async {
 for (final line in File(args.single).readAsLinesSync()) {
   final item=SegmentItemModel.fromJson((jsonDecode(line) as List).single);
   final race=Playback();
   final stale=race.querySponsorBlock(bvid:'A',cid:1);
   final fresh=race.querySponsorBlock(bvid:'B',cid:2);
   SponsorBlock.jobs[2]!.complete(Success([item]));
   await fresh;
   SponsorBlock.jobs[1]!.complete(Success([item]));
   await stale;
   if(race.accepted.length!=1)throw 'stale result';
   print('ok: ignored previous video after switch');
   final dm=item.uuid.startsWith('danmu-');
   final start=dm?252383:250000,end=dm?360000:362000;
   final p=Playback();
   if(item.segment.first!=start||item.segment.last!=end) throw 'bad interval';
   p._segmentList.add(SegmentModel((item.segment.first,item.segment.last)));
   if(p.getFirstSegment()!=null)throw 'jump at open';
   for (int t=0;t<start;t+=500) p._onPosChanged(Duration(milliseconds:t));
   if(p.seeks.isNotEmpty)throw 'too early';
   for (int t=start;t<=end+1000;t+=500) p._onPosChanged(Duration(milliseconds:t));
   p._onPosChanged(Duration(milliseconds:start+1000));
   if(p.seeks.single!=end)throw 'seek target/number';
   print('ok ${item.uuid}: 0 -> no seek, ${start}ms -> ${end}ms once, rewound -> no second seek');
 }
}
"""
Path("timeline.dart").write_text(src,encoding="utf8")
