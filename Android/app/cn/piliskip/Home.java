package cn.piliskip;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

public final class Home extends Activity {
    final Handler handler=new Handler(Looper.getMainLooper());
    TextView status,detail;
    Button launch,stop;
    int px(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable tile(int color,int r){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(px(r));return d;
    }
    <T extends View> T row(LinearLayout parent,T view,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=px(margin);parent.addView(view,p);return view;
    }
    TextView label(LinearLayout group,String text,int size,int color,boolean bold,int margin){
        TextView v=row(group,new TextView(this),margin);v.setText(text);v.setTextSize(size);v.setTextColor(color);
        v.setLineSpacing(px(2),1.04f);if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    Button button(LinearLayout group,String label,boolean primary,int margin){
        Button b=row(group,new Button(this),margin);b.setAllCaps(false);b.setText(label);b.setTextSize(16);b.setMinHeight(px(48));
        b.setTextColor(primary?Color.WHITE:0xffa22450);b.setBackground(tile(primary?0xffbd265b:0xfffbe8ef,15));return b;
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout l=row(parent,new LinearLayout(this),16);l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(tile(Color.WHITE,22));l.setPadding(px(19),px(16),px(19),px(18));return l;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content);
        content.setPadding(px(20),px(14),px(20),px(30));
        scroll.setOnApplyWindowInsetsListener((v,w)->{
            v.setPadding(w.getSystemWindowInsetLeft(),w.getSystemWindowInsetTop(),w.getSystemWindowInsetRight(),w.getSystemWindowInsetBottom());return w;});
        int ink=0xff281f29,grey=0xff625b67,rose=0xffb12356;
        label(content,"PiliPlus   /   安卓辅助版",14,rose,true,8);
        label(content,"弹幕空降助手",30,ink,true,5);
        LinearLayout top=card(content);
        status=label(top,"",18,ink,true,0);
        detail=label(top,"",14,grey,false,5);
        launch=button(top,"启用并打开 PiliPlus",true,14);
        launch.setOnClickListener(v->begin());
        stop=button(top,"停止助手",false,10);
        stop.setOnClickListener(v->{stopService(new Intent(this,LocalService.class));handler.postDelayed(this::refresh,300);});
        LinearLayout help=card(content);
        label(help,"首次使用",18,ink,true,0);
        label(help,"1   复制下方地址，点上方按钮打开 PiliPlus。",15,grey,false,12);
        TextView address=label(help,Bridge.BASE,15,ink,true,10);address.setTypeface(Typeface.MONOSPACE);address.setTextIsSelectable(true);
        button(help,"复制本机地址",false,8).setOnClickListener(v->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("空降助手",Bridge.BASE));
            Toast.makeText(this,"已复制",Toast.LENGTH_SHORT).show();
        });
        label(help,"2   在「设置 → 其它设置」打开「空降助手」开关，再点它的名称进入配置。",15,grey,false,14);
        label(help,"3   将「服务器地址」改成复制的地址。把「赞助/恰饭」设为「跳过一次」，再打开新视频。",15,grey,false,10);
        label(help,"以后从本助手进入 PiliPlus。空闲 100 分钟后自动停止，也可从通知或这里停止。停用时可在原版空降设置中重置服务器地址。",14,grey,false,13);
        label(content,"查询 B 站公开弹幕及 bsb.prts.cc 社区标记。视频编号会发给社区及其 HTTPS 镜像。不读取账号，不上传跳过记录。",13,grey,false,16);
        setContentView(scroll);
    }
    @Override protected void onResume(){super.onResume();refresh();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
    void refresh(){
        Bridge b=LocalService.bridge;
        status.setText(b==null?"尚未启用":"本机服务已启动");
        detail.setText(b==null?"请先安装原版 PiliPlus，首次使用需设置一次地址。":"已收到 "+b.count.get()+" 次视频查询。返回后可在此核对连接。");
        stop.setVisibility(b==null?View.GONE:View.VISIBLE);
        launch.setText(b==null?"启用并打开 PiliPlus":"打开 PiliPlus");
        launch.setEnabled(true);
    }
    void begin(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED
            && !getPreferences(0).getBoolean("asked",false)){
            getPreferences(0).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);return;
        }
        launch.setEnabled(false);
        try{startForegroundService(new Intent(this,LocalService.class));awaitService(0);}
        catch(RuntimeException e){refresh();detail.setText("系统未允许启动，请保持本页面在前台再试。");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);if(code==1)begin();
    }
    void awaitService(int attempt){
        if(isDestroyed()||isFinishing())return;
        if(LocalService.bridge!=null){refresh();openPlayer(this);}
        else if(attempt<20){handler.postDelayed(()->awaitService(attempt+1),100);}
        else {refresh();detail.setText("未能启动，请检查 38765 端口是否被占用。");}
    }
    static void openPlayer(Context c){
        for(String pkg:new String[]{"com.example.piliplus","com.example.piliplus.dev"}){
            Intent i=c.getPackageManager().getLaunchIntentForPackage(pkg);
            if(i!=null)try{c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return;}catch(RuntimeException ignored){}
        }
        Toast.makeText(c,"未找到官方版 PiliPlus，请先安装或手动打开客户端。",Toast.LENGTH_LONG).show();
    }
}
