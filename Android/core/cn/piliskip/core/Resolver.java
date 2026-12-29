package cn.piliskip.core;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Read-only resolver for the PiliPlus SponsorBlock GET endpoint. Call off the UI thread. */
public final class Resolver {
    private Resolver(){}
    private static final int DM_LIMIT = 8*1024*1024;
    private static final ThreadPoolExecutor IO=new ThreadPoolExecutor(
        0,6,15,TimeUnit.SECONDS,new SynchronousQueue<Runnable>(),r->{
            Thread t=new Thread(r,"PiliSkip-lookup");t.setDaemon(true);return t;
        });
    private static int left(long deadline) throws InterruptedIOException {
        long ms=TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime());
        if(ms<=0||Thread.currentThread().isInterrupted())throw new InterruptedIOException("deadline");
        return (int)Math.min(ms,7200);
    }
    private static <T> Future<T> start(Callable<T> fn){
        try{return IO.submit(fn);}catch(RejectedExecutionException e){return null;}
    }
    private static <T> T take(Future<T> f,long deadline,T fallback){
        if(f==null)return fallback;
        try{return f.get(Math.max(0,deadline-System.nanoTime()),TimeUnit.NANOSECONDS);}
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(ExecutionException|TimeoutException|CancellationException ignored){}
        finally{if(!f.isDone())f.cancel(true);}
        return fallback;
    }
    private static final class Limit extends FilterInputStream {
        private int room; private final long deadline;
        Limit(InputStream stream,int limit,long deadline){super(stream);this.room=limit;this.deadline=deadline;}
        @Override public int read() throws IOException{
            left(deadline);int n=in.read();
            if(n>=0&&--room<0)throw new IOException("size limit");
            return n;
        }
        @Override public int read(byte[] b,int off,int len) throws IOException {
            left(deadline);int n=in.read(b,off,Math.min(room+1,len));
            if(n>0&&(room-=n)<0)throw new IOException("size limit");
            return n;
        }
    }
    interface ReaderTask<T>{ T read(InputStream input)throws Exception; }
    // Bilibili commonly serves raw DEFLATE instead of a zlib-wrapped stream.
    static <T> T unpack(InputStream input,int cap,long deadline,ReaderTask<T> task)throws Exception{
        BufferedInputStream stream=new BufferedInputStream(new Limit(input,cap,deadline),8192);
        stream.mark(4);int a=stream.read(),b=stream.read();stream.reset();
        Inflater inflater=null;
        try{
            InputStream decoded=stream;
            if(a==31&&b==139)decoded=new GZIPInputStream(stream,8192);
            else if(a!='<'&&a!='['&&a!='{'&&a!=' '&&a!='\n'&&a!='\r'&&a!='\t'){
                boolean zlib=(a&15)==8&&(a>>4)<=7&&((a<<8)+b)%31==0;
                inflater=new Inflater(!zlib);
                decoded=new InflaterInputStream(stream,inflater,8192);
            }
            try(InputStream bounded=new Limit(decoded,cap,deadline)){return task.read(bounded);}
        }finally{if(inflater!=null)inflater.end();}
    }
    private static <T> T get(String address,boolean community,int cap,long deadline,ReaderTask<T> task)throws Exception{
        URL u=new URL(address);
        for(int redirects=0;redirects<=3;redirects++){
            if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||
               (u.getPort()!=-1&&u.getPort()!=443))throw new IOException("invalid URL");
            HttpURLConnection conn=(HttpURLConnection)u.openConnection(Proxy.NO_PROXY);
            try{
                conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
                conn.setConnectTimeout(Math.min(left(deadline),1800));
                conn.setReadTimeout(Math.min(left(deadline),2300));
                conn.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android) PiliPlus-Danmu/1.0");
                conn.setRequestProperty("Accept-Encoding","gzip, deflate");
                if(community){
                    conn.setRequestProperty("Origin","PiliPlus");
                    conn.setRequestProperty("x-ext-version","2.2.2");
                    conn.setRequestProperty("Accept","application/json");
                }else conn.setRequestProperty("Referer","https://www.bilibili.com/");
                int status=conn.getResponseCode();
                if(status==301||status==302||status==303||status==307||status==308){
                    String location=conn.getHeaderField("Location");
                    if(location==null||location.length()>2048)throw new IOException("bad redirect");
                    URL next=new URL(u,location);
                    if(!community&&!u.getHost().equalsIgnoreCase(next.getHost()))throw new IOException("off host");
                    u=next;continue;
                }
                if(status!=200||conn.getContentLength()>cap)throw new IOException("unavailable");
                try(InputStream raw=conn.getInputStream()){return unpack(raw,cap,deadline,task);}
            }finally{conn.disconnect();}
        }
        throw new IOException("redirects");
    }
    private static String body(InputStream input)throws IOException{
        ByteArrayOutputStream dst=new ByteArrayOutputStream(4096);
        byte[] buf=new byte[8192];int n;
        while((n=input.read(buf))!=-1)dst.write(buf,0,n);
        return dst.toString("UTF-8");
    }
    // Public XML contains one chatid and flat d tags. No external XML or entity processing.
    // Retain at most a single bounded tag and short comment at a time.
    static Detector parseXml(InputStream input,String cid)throws IOException {
        Detector d=new Detector();
        Reader reader=new InputStreamReader(input,StandardCharsets.UTF_8);
        String expected=cid+"</chatid";
        char[] chunk=new char[8192];
        StringBuilder token=new StringBuilder(320);
        boolean matched=false,ended=false,oversize=false;
        String props=null;
        int size,count=0;
        while((size=reader.read(chunk))!=-1){
            for(int k=0;k<size;k++){
                char c=chunk[k];
                if(c!='>'){
                    if(token.length()>=512)oversize=true;
                    else token.append(c);
                    continue;
                }
                if(!oversize){
                    String s=token.toString();
                    if(s.equals(expected))matched=true;
                    if(s.endsWith("</i"))ended=true;
                    if(props!=null&&s.endsWith("</d")&&s.length()<=291&&count<60000){
                        addOne(d,props,s.substring(0,s.length()-3));count++;
                    }
                    props=null;
                    int start=s.indexOf("<d p=\"");
                    if(start>=0){
                        int stop=s.indexOf('"',start+6);
                        if(stop>start+6&&stop-start-6<=255)props=s.substring(start+6,stop);
                    }
                }else props=null;
                token.setLength(0);oversize=false;
            }
        }
        if(!matched||!ended)throw new IOException("wrong part or truncated XML");
        return d;
    }
    private static void addOne(Detector d,String props,String text){
        int p=props.indexOf(',');
        if(p<=0||p+2>=props.length()||props.charAt(p+2)!=','||props.charAt(p+1)<'1'||props.charAt(p+1)>'6')return;
        int prev=p;
        for(int n=1;n<6;n++){
            prev=props.indexOf(',',prev+1);if(prev<0)return;
        }
        int end=props.indexOf(',',prev+1);
        if(end<=prev+1)return;
        try{d.add(Double.parseDouble(props.substring(0,p)),props.substring(prev+1,end),text);}
        catch(NumberFormatException ignored){}
    }
    private static final class Community{
        final List<Detector.Mark> ads=new ArrayList<>();
        double duration;
    }
    private static Community lookup(String bv,String cid,long deadline)throws Exception{
        String data=get("https://bsb.prts.cc/api/skipSegments?videoID="+bv+"&cid="+cid,true,256*1024,deadline,Resolver::body);
        JSONArray arr=new JSONArray(data);Community result=new Community();
        if(arr.length()>512)return result;
        for(int i=0;i<arr.length();i++){
            JSONObject item=arr.optJSONObject(i);
            if(item==null||!cid.equals(item.optString("cid")))continue;
            double dur=item.optDouble("videoDuration",0);
            if(dur>0&&dur<86400)result.duration=dur;
            JSONArray s=item.optJSONArray("segment");
            if(!"sponsor".equals(item.optString("category"))||!"skip".equals(item.optString("actionType"))||
                s==null||s.length()!=2)continue;
            double a=s.optDouble(0),b=s.optDouble(1);int votes=item.optInt("votes",0);
            if(a>=0&&b-a>=1&&b-a<=360&&votes>=0&&(dur==0||(b<=dur+1&&b-a<dur*.95)))
                result.ads.add(new Detector.Mark(a,b,votes));
        }
        return result;
    }
    private static double duration(String bv,String cid,long deadline)throws Exception{
        String s=get("https://api.bilibili.com/x/player/pagelist?bvid="+bv,false,1024*1024,deadline,Resolver::body);
        JSONArray list=new JSONObject(s).optJSONArray("data");
        if(list!=null)for(int i=0;i<list.length();i++){
            JSONObject item=list.optJSONObject(i);
            if(item!=null&&cid.equals(item.optString("cid")))return item.optDouble("duration",0);
        }
        return 0;
    }
    private static String merge(String cid,double dur,List<Detector.Mark> sponsors,List<Detector.Mark> local)throws Exception{
        if(!(dur>0&&dur<86400))return "[]";
        JSONArray result=new JSONArray();
        List<Detector.Mark> accepted=new ArrayList<>();
        for(int group=0;group<2;group++){
            for(Detector.Mark mark:(group==0?sponsors:local)){
                if(accepted.size()>=12)break;
                if(mark.start<0||mark.end>dur+1||mark.end-mark.start>=dur*.95)continue;
                boolean conflict=false;
                for(Detector.Mark other:accepted)
                    if(other.end+3>=mark.start&&mark.end+3>=other.start){conflict=true;break;}
                if(conflict)continue;
                accepted.add(mark);
                JSONObject j=new JSONObject();
                j.put("cid",cid).put("category","sponsor").put("actionType","skip");
                j.put("segment",new JSONArray().put(mark.start).put(Math.min(mark.end,dur)));
                j.put("UUID",(group==0?"community-":"danmu-")+cid+"-"+accepted.size());
                j.put("videoDuration",dur).put("votes",mark.votes);result.put(j);
            }
        }
        return result.toString();
    }
    public static String resolve(String bv,String cid){
        if(bv==null||cid==null||bv.length()!=12||cid.length()>18||
           !bv.matches("BV[A-Za-z0-9]{10}")||!cid.matches("[1-9][0-9]{0,17}"))return "[]";
        long now=System.nanoTime(),first=now+4600000000L,end=now+7200000000L;
        try{
            Future<Community> a=start(()->lookup(bv,cid,first));
            Future<Detector> b=start(()->get("https://comment.bilibili.com/"+cid+".xml",false,
                DM_LIMIT,first,in->parseXml(in,cid)));
            Community community=take(a,first,new Community());
            Detector dm=take(b,first,new Detector());
            double dur=community.duration;
            if(dur<=0&&(!community.ads.isEmpty()||!dm.finish(0).isEmpty())){
                dur=take(start(()->duration(bv,cid,end)),end,0.0);
            }
            if(dur<=0)return "[]";
            return merge(cid,dur,community.ads,dm.finish(dur));
        }catch(Exception ignored){return "[]";}
    }
}

