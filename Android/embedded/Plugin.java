package cn.piliskip.core;

import android.os.Handler;
import android.os.Looper;
import io.flutter.plugin.common.MethodChannel;
import io.flutter.embedding.engine.FlutterEngine;
import java.util.concurrent.*;
import java.util.LinkedHashMap;

/** Runs work only on demand. No listener, foreground service or background polling. */
public final class Plugin {
    private static final ExecutorService pool = new ThreadPoolExecutor(0, 3, 15, TimeUnit.SECONDS, new SynchronousQueue<Runnable>());
    private static final Handler main=new Handler(Looper.getMainLooper());
    static final class Entry {
        final long at=System.nanoTime(); final String result;
        Entry(String s){result=s;}
    }
    private static final LinkedHashMap<String,Entry> cache=new LinkedHashMap<>();
    public static void attach(FlutterEngine engine){
        MethodChannel ch=new MethodChannel(engine.getDartExecutor().getBinaryMessenger(),"cn.piliskip/resolve");
        ch.setMethodCallHandler((call, reply)->{
            if(!call.method.equals("resolve")){reply.notImplemented();return;}
            String bv=call.argument("bv"),cid=call.argument("cid");
            if(bv==null||cid==null||!bv.matches("BV[A-Za-z0-9]{10}")||!cid.matches("[1-9][0-9]{0,17}")){
                reply.success("[]");return;
            }
            String key=bv+":"+cid;
            Entry hit=cache.get(key);
            if(hit!=null&&System.nanoTime()-hit.at<TimeUnit.MINUTES.toNanos(5)){
                reply.success(hit.result);return;
            }
            try {
                pool.execute(()->{
                    try{
                        String value=Resolver.resolve(bv,cid);
                        main.post(()->{
                            if(cache.size()>=32)cache.remove(cache.keySet().iterator().next());
                            cache.put(key,new Entry(value));
                            reply.success(value);
                        });
                    }catch(Exception e){main.post(()->reply.error("failed","query unavailable",null));}
                });
            } catch(RejectedExecutionException e){reply.success("[]");}
        });
    }
}
