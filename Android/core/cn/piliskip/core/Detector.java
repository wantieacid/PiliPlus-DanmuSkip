package cn.piliskip.core;

import java.util.*;

/** Per-part timestamp voting. Does not retain raw messages or sender identities. */
final class Detector {
    static final class Mark {
        final double start, end;
        final int votes;
        Mark(double start,double end,int votes){ this.start=start; this.end=end; this.votes=votes; }
    }
    private static final class Hint {
        double at; int user, wording, target;
        boolean guide, clock, ad;
    }
    private final List<Hint> hints = new ArrayList<>();
    private static final String[] BEFORE={"元","￥","¥","$","第","价格","售价","型号","预算","公元","花了"};
    private static final String[] AFTER={"年","月","元","块","万","亿","刀","美元","人民币","人","次","米","公里","斤","公斤","分","秒","帧","p","k","hz","g","w","mb","tb","mah","mm","%",":"};
    private static final String[] PREFIX={"空降","空降兵","跳伞","快进","指路","传送","坐标","跳到","跳","跳过","跳转","直达","拉","拖","折跃","跃迁","降落","sf","广告结束","恰饭结束"};
    private static final String[] SUFFIX={"工程","认证","指挥部","空降","跳伞","传送门","航班","号机长","导航","不用谢","不谢"};
    private static final String[] IGNORE={"别跳","不要跳","不用跳","别空降","不要空降","别信","别去","假的","不是广告","没广告","没有广告","不是恰饭","空降成功","安全着陆","欢迎回来","省流","高能","名场面","剧透","片头","片尾","正片","精彩","回放","循环","生日","打卡","报到"};
    private static final String[] ADS={"广告","广子","恰饭","商单","赞助","推广","口播"};
    private static boolean has(String s,String[] words){for(String x:words)if(s.contains(x))return true;return false;}
    private static boolean starts(String s,String[] words){for(String x:words)if(s.startsWith(x))return true;return false;}
    private static boolean ends(String s,String[] words){for(String x:words)if(s.endsWith(x))return true;return false;}
    private static int digit(char c){
        if(c<128)return c>='0'&&c<='9'?c-'0':-1;
        switch(c){
            case '〇':case '零':case '洞':case '○':return 0;
            case '一':case '壹':case '幺':return 1;
            case '二':case '贰':case '两':return 2;
            case '三':case '叁':return 3;
            case '四':case '肆':return 4;
            case '五':case '伍':return 5;
            case '六':case '陆':return 6;
            case '七':case '柒':case '拐':return 7;
            case '八':case '捌':return 8;
            case '九':case '玖':return 9;
            default:return -1;
        }
    }
    private final char[] buf=new char[96];
    private String normalize(String s){
        int n=0;boolean number=false;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c>=0xff01&&c<=0xff5e)c-=0xfee0;
            if(c<=32||c==0x3000||c==0x200b||c==0xfeff)continue;
            if(n==buf.length||c==0xfffd)return "";
            if(c>='A'&&c<='Z')c+=32;
            if(c=='拾')c='十';
            if(!number)number=digit(c)>=0||c=='十';
            buf[n++]=c;
        }
        if(!number)return "";
        while(n>0&&"!?。~.,、…".indexOf(buf[n-1])>=0)n--;
        return n<3?"":new String(buf,0,n);
    }
    private int pos;
    private int read(String s){
        int start=pos,v=0;
        while(pos<s.length()&&digit(s.charAt(pos))>=0){
            if(pos-start<4)v=v*10+digit(s.charAt(pos));
            pos++;
        }
        if(pos<s.length()&&s.charAt(pos)=='十'&&pos-start<=1){
            v=(pos==start?1:v)*10;pos++;
            if(pos<s.length()&&digit(s.charAt(pos))>=0)v+=digit(s.charAt(pos++));
        }
        return pos==start||pos-start>4?-1:v;
    }
    private boolean extract(String s,Hint h){
        for(pos=0;pos<s.length();){
            if(digit(s.charAt(pos))<0&&s.charAt(pos)!='十'){pos++;continue;}
            int begin=pos, val=read(s);
            if(val<0)return false;
            int width=pos-begin;
            boolean stamp=pos<s.length()&&":分.".indexOf(s.charAt(pos))>=0;
            int mm,ss;boolean dot=false;
            if(stamp){
                char sep=s.charAt(pos++);dot=sep=='.';
                if(width>3||val>99)return false;
                if(sep=='分'&&pos<s.length()&&s.charAt(pos)=='钟')pos++;
                int p=pos;mm=val;ss=read(s);
                if(ss<0||ss>59||(sep!='分'&&pos-p!=2))return false;
                if(pos<s.length()&&s.charAt(pos)=='秒')pos++;
            }else{
                if(width<3||s.substring(begin,pos).contains("十"))continue;
                mm=val/100;ss=val%100;if(ss>59)return false;
            }
            String before=s.substring(0,begin),after=s.substring(pos);
            if(ends(before,BEFORE)||starts(after,AFTER))return false;
            while(begin>0&&":,→至到-".indexOf(s.charAt(begin-1))>=0)begin--;
            before=s.substring(0,begin);
            boolean guide=ends(before,PREFIX)||starts(after,SUFFIX);
            if(!guide&&begin>0&&s.charAt(begin-1)>='a'&&s.charAt(begin-1)<='z')return false;
            if(dot&&!guide)return false;
            if(!stamp&&!guide&&((val>=1900&&val<=2099)||val==233||val==2333||val==520||val==521||
                val==1314||val==114||val==514||val==404||val==250||val==110||val==120||val==123||
                val==1234||val==1024||val==911||val%111==0||val%1111==0))return false;
            if(h.target!=0||(mm==0&&ss==0))return false;
            h.target=mm*60+ss;h.guide=guide;h.clock=stamp&&!dot;
        }
        if(h.target==0||h.target-h.at<8||h.target-h.at>180||has(s,IGNORE))return false;
        h.ad=has(s,ADS);
        return true;
    }
    void add(double at,String uid,String text){
        if(hints.size()>=4096||text.length()>288||uid.isEmpty()||uid.equals("0")||uid.length()>128||!(at>=0&&at<6000))return;
        String s=normalize(text);
        if(s.isEmpty())return;
        Hint h=new Hint();h.at=at;
        if(!extract(s,h))return;
        h.user=uid.hashCode();h.wording=s.hashCode();hints.add(h);
    }
    List<Mark> finish(double duration){
        List<Mark> out=new ArrayList<>();
        if(hints.size()<2)return out;
        Collections.sort(hints,(x,y)->x.target!=y.target?x.target-y.target:Double.compare(x.at,y.at));
        List<Hint> window=new ArrayList<>();
        Hint[] group=new Hint[16];int[] times=new int[16];
        for(int b=0;b<hints.size();){
            int target=hints.get(b).target;window.clear();
            for(int k=b;k<hints.size()&&hints.get(k).target<=target+2;k++){
                Hint h=hints.get(k);
                if(duration<=0||h.target<=duration-2)window.add(h);
            }
            while(b<hints.size()&&hints.get(b).target==target)b++;
            Collections.sort(window,(x,y)->Double.compare(x.at,y.at));
            for(int a=0;a+1<window.size();a++){
                int n=0,guides=0,clocks=0,ads=0,variants=0;
                for(int j=a;j<window.size()&&j<a+48&&n<16;j++){
                    Hint h=window.get(j);
                    if(h.at-window.get(a).at>18)break;
                    boolean dup=false,same=false;
                    for(int k=0;k<n;k++){
                        dup|=group[k].user==h.user;same|=group[k].wording==h.wording;
                    }
                    if(dup)continue;
                    group[n]=h;times[n++]=h.target;
                    if(!same)variants++;if(h.guide)guides++;if(h.clock)clocks++;if(h.ad)ads++;
                }
                if(n<2||(group[0].at<15&&!(ads>0&&n>=3&&guides>=2)))continue;
                if(variants<2&&guides<3)continue;
                boolean strong=guides>=2||(guides>0&&(ads>0||clocks>0))||(ads>0&&clocks>=2);
                boolean weak=n>=3&&(guides>0||clocks>=2||ads>0||variants>=3||n>=4);
                if(!strong&&!weak)continue;
                double start=group[0].at;
                if(n>=4)start=group[Math.min(n,6)/2].at;
                else if(group[1].at-start>5)start=group[1].at;
                if(group[n-1].at-group[0].at>=5)start++;
                Arrays.sort(times,0,n);double end=times[(n-1)/2];
                if(end-start<8)continue;
                Mark m=new Mark(start,end,n);
                int last=out.size()-1;
                if(last>=0&&out.get(last).end>start){
                    if(n>out.get(last).votes)out.set(last,m);
                }else out.add(m);
                break;
            }
        }
        return out;
    }
}
