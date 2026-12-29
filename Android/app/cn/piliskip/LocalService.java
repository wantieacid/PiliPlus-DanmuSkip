package cn.piliskip;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

public final class LocalService extends Service {
    static volatile Bridge bridge;
    static final String STOP="cn.piliskip.STOP";
    static final long IDLE=TimeUnit.MINUTES.toMillis(100);
    static final String CHANNEL="watching";
    final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable check=new Runnable(){
        public void run(){
            Bridge b=bridge;if(b==null)return;
            long left=IDLE-TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-b.last);
            if(left<=0)stopSelf();
            else handler.postDelayed(this,left);
        }
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i==null||STOP.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"播放时运行",NotificationManager.IMPORTANCE_LOW));
        int pf=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,Home.class).setAction("details"),pf);
        PendingIntent end=PendingIntent.getService(this,2,new Intent(this,LocalService.class).setAction(STOP),pf);
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.small).setContentTitle("弹幕空降助手正在运行")
             .setContentText("仅响应本机播放查询，空闲 100 分钟后停止").setOngoing(true).setContentIntent(open)
             .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"停止",end).build()).build();
        startForeground(3,n);
        if(bridge==null){
            try{bridge=new Bridge();}
            catch(IOException|RuntimeException e){
                Toast.makeText(this,"本机端口 38765 不可用，请稍后重试",Toast.LENGTH_LONG).show();
                stopSelf();return START_NOT_STICKY;
            }
        }
        bridge.last=System.nanoTime();
        handler.removeCallbacks(check); handler.postDelayed(check,IDLE);
        
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        handler.removeCallbacks(check);Bridge b=bridge;bridge=null;
        if(b!=null)b.close();
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}

