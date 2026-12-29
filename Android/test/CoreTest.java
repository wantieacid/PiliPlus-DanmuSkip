package cn.piliskip.core;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
public class CoreTest {
    static int checks;
    static void check(boolean result,String label){checks++;if(!result)throw new AssertionError(label);}
    static void comment(double at,int target,String name,String... texts){
        Detector d=new Detector();
        for(int i=0;i<texts.length;i++)d.add(at+1.2*i,""+(i+1),texts[i]);
        List<Detector.Mark> marks=d.finish(0);
        check(target==0?marks.isEmpty():marks.size()==1&&marks.get(0).end==target,name);
    }
    static Detector parse(String file,String cid,int limit) throws Exception{
        try(InputStream in=new FileInputStream(file)){
            return Resolver.unpack(in,limit,System.nanoTime()+5000000000L,s->Resolver.parseXml(s,cid));
        }
    }
    static void sample(String file,String cid,int dur,double start,int end) throws Exception{
        long t=System.nanoTime();
        Detector d=parse(file,cid,8*1024*1024);
        List<Detector.Mark> marks=d.finish(dur);
        check(marks.size()==1,"exactly 1");
        Detector.Mark m=marks.get(0);
        System.out.printf("%s %.3f..%.3f votes=%d %.1f ms%n",cid,m.start,m.end,m.votes,(System.nanoTime()-t)/1e6);
        check(Math.abs(m.start-start)<4&&m.end==end,"correct interval");
        check(d.finish(m.end).isEmpty(),"duration");
    }
    public static void main(String[] args)throws Exception{
        if (args.length == 2) {
            sample(args[0],"39097207720",2465,253.118,360);
            sample(args[1],"38688196002",2409,266.2,369);
            try{parse(args[1],"123",8*1024*1024);throw new AssertionError("wrong cid");}catch(IOException ok){checks++;}
            try{parse(args[1],"38688196002",350000);throw new AssertionError("size");}catch(IOException ok){checks++;}
        }
        check(Resolver.resolve("BVbad","1").equals("[]"),"invalid");
        check(Resolver.resolve("BV1jCJs6UE9S","2&cid=3").equals("[]"),"invalid cid");
        Detector d=new Detector();d.add(361,"a","705工程");d.add(362,"a","空降7:05");d.add(363,"","空降7:05");d.add(364,"0","空降7:05");d.add(384,"b","空降7:05");
        check(d.finish(450).isEmpty(),"uid time spread");
        d.add(360,"c","坐标705");d.add(220,"d","505工程");d.add(221,"b","空降5:05");
        check(d.finish(900).size()==2&&d.finish(900).get(1).votes==2,"unordered");
        Detector early=new Detector();for(int t:new int[]{100,106,108,110,111,111,114,115,116,117,118})
            early.add(t,""+t,t==110?"空降3:00":"300工程");
        check(early.finish(0).get(0).start==111,"early warning");
        comment(361,425,"compact","705工程","0705工程");
        comment(361,425,"clock","空降 7：05","07:05");
        comment(261,350,"chinese","感谢伍伍零工程","空降五分五十秒");
        comment(451,610,"chinese tens","跳伞十分十秒","坐标１０１０");
        comment(605,682,"sf","SF1122","1122工程");
        comment(196,290,"zero","折跃坐标洞四五洞","空降4:50");
        comment(190,242,"median","空降4:03","0401工程","坐标402");
        comment(361,425,"weak 3","今天吃了705个饺子","我的航班是705","0705快跑");
        comment(361,425,"weak 4","705哈哈","705哈哈","705哈哈","0705哈哈");
        comment(3,65,"early ad","广告空降1:05","0105工程","1:05");
        comment(361,425,"same guide 3","705工程","705工程","705工程");
        comment(361,0,"single","705工程");
        comment(361,0,"weak 2","今天吃了705个饺子","航班705");
        comment(361,0,"weak duplicate","705","705","705","705","705");
        comment(361,0,"punctuation","705！","705","705。","705~");
        comment(1,0,"opening","705工程","空降1:05","105工程","坐标105");
        comment(1150,0,"spam year","2024","2024年","2024打卡","2024报到","我在2024");
        comment(375,0,"price","710元","710块","710美元","￥710");
        comment(375,0,"size","710mm","710米","710斤","710公斤");
        comment(375,0,"model","a710","GTX710","型号710","710p");
        comment(375,0,"negative","别空降710","不用跳710工程","没广告空降7:10");
        comment(375,0,"not ad","名场面空降710","正片空降7:10","快进到710高能");
        comment(375,0,"invalid","空降7:70","770工程","7:70");
        comment(422,0,"too late","空降7:05","705工程","7:05");
        comment(30,0,"too far","空降7:05","705工程","7:05");
        comment(375,0,"different","空降7:10","715工程","7:19");
        comment(375,0,"multiple","空降7:10再看7:45","710工程快进740");
        comment(375,0,"decimal","7.10","价格7.10","7.10块");
        comment(375,0,"UID text cap","空降7:10","1111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111");
        System.out.println("Passed "+checks);
    }
}
