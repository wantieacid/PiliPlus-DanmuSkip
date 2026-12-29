package cn.piliskip;

import cn.piliskip.core.Resolver;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** Local read-only endpoint, never forwards client headers, cookies, or extra parameters. */
public final class Bridge implements Closeable {
    static final int PORT=38765;
    static final String BASE="http://127.0.0.1:"+PORT;
    private final ServerSocket server;
    private final ExecutorService clients = new ThreadPoolExecutor(1,4,30,TimeUnit.SECONDS,new SynchronousQueue<Runnable>());
    private final ExecutorService lookups = new ThreadPoolExecutor(0,3,30,TimeUnit.SECONDS,new SynchronousQueue<Runnable>());
    private final LinkedHashMap<String,Entry> cache=new LinkedHashMap<>();
    private static final Pattern BV=Pattern.compile("BV[A-Za-z0-9]{10}"), CID=Pattern.compile("[1-9][0-9]{0,17}");
    final AtomicInteger count=new AtomicInteger();
    volatile long last=System.nanoTime();
    static final class Entry {
        final long at=System.nanoTime(); final Future<String> data;
        Entry(Future<String> f){data=f;}
    }
    public Bridge() throws IOException {
        server=new ServerSocket();
        try{server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),PORT),4);}
        catch(IOException e){server.close();throw e;}
        new Thread(this::accept,"PiliSkip-local").start();
    }
    private void accept(){
        while(!server.isClosed()){
            try{
                Socket s=server.accept();
                try{clients.execute(()->handle(s));}catch(RejectedExecutionException e){s.close();}
            }catch(IOException ex){break;}
        }
    }
    private String get(String bv,String cid) {
        Entry entry;
        String id=bv+"-"+cid;
        synchronized(cache) {
            entry=cache.get(id);
            if(entry==null||System.nanoTime()-entry.at>TimeUnit.MINUTES.toNanos(5)){
                if(cache.size()>=32)cache.remove(cache.keySet().iterator().next());
                try{
                    entry=new Entry(lookups.submit(()->Resolver.resolve(bv,cid)));
                    cache.put(id,entry);
                }catch(RejectedExecutionException e){return "[]";}
            }
        }
        try{
            String s=entry.data.get(7200,TimeUnit.MILLISECONDS);
            if(s!=null&&s.length()<=65536&&s.startsWith("[")&&s.endsWith("]"))return s;
        }catch(Exception ignored){}
        synchronized(cache){if(cache.get(id)==entry)cache.remove(id);}
        return "[]";
    }
    private static void reply(Socket s,String code,String body) throws IOException{
        byte[] data=body.getBytes(StandardCharsets.UTF_8);
        String h="HTTP/1.1 "+code+"\r\nContent-Type: application/json; charset=utf-8\r\nCache-Control: no-store\r\nConnection: close\r\nContent-Length: "+data.length+"\r\n\r\n";
        OutputStream out=s.getOutputStream();out.write(h.getBytes(StandardCharsets.US_ASCII));out.write(data);out.flush();
    }
    private void handle(Socket sock){
        try(Socket s=sock){
            s.setSoTimeout(2200);
            InputStream in=new BufferedInputStream(s.getInputStream());
            StringBuilder head=new StringBuilder();
            int tail=0;
            while(head.length()<16384){
                int b=in.read();if(b==-1)return;
                head.append((char)b);tail=(tail<<8)|b;
                if(tail==0x0d0a0d0a)break;
            }
            if(tail!=0x0d0a0d0a)return;
            String[] lines=head.toString().split("\r\n");
            String[] request=lines[0].split(" ");
            if(request.length!=3||!"GET".equals(request[0])){reply(s,"405 Method Not Allowed","{}");return;}
            boolean host=false;
            for(int i=1;i<lines.length;i++){
                int j=lines[i].indexOf(':');if(j<1)continue;
                String k=lines[i].substring(0,j).trim(),v=lines[i].substring(j+1).trim();
                if(k.equalsIgnoreCase("Host"))host=v.equals("127.0.0.1:"+PORT);
                if((k.equalsIgnoreCase("Origin")&&!v.equalsIgnoreCase("PiliPlus"))||k.equalsIgnoreCase("Sec-Fetch-Site")){
                    reply(s,"403 Forbidden","{}");return;
                }
            }
            if(!host){reply(s,"403 Forbidden","{}");return;}
            String url=request[1];
            if(url.equals("/api/ready")){reply(s,"200 OK","{}");return;}
            if(!url.startsWith("/api/skipSegments?")){reply(s,"404 Not Found","{}");return;}
            String bv="",cid="";
            for(String p:url.substring(url.indexOf('?')+1).split("&")){
                if(p.startsWith("videoID="))bv=p.substring(8);
                if(p.startsWith("cid="))cid=p.substring(4);
            }
            if(!BV.matcher(bv).matches()||!CID.matcher(cid).matches()){reply(s,"400 Bad Request","[]");return;}
            last=System.nanoTime();count.incrementAndGet();
            reply(s,"200 OK",get(bv,cid));
        }catch(IOException|RuntimeException ignored){}
    }
    public void close(){
        try{server.close();}catch(IOException ignored){}
        clients.shutdownNow();lookups.shutdownNow();synchronized(cache){cache.clear();}
    }
}
