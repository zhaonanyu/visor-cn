package cn.local.visorlink;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class Home extends Activity {
 Bridge b;
 LinearLayout page,box;
 TextView header,wx,detail,map;
 Switch auto;
 final int ink=0xff14383a, green=0xff006c5a,dim=0xff50686a;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable bg(int color,int r){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(r));return d;}
 TextView text(String s,int size,int c,boolean bold){
   TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(c);v.setLineSpacing(dp(2),1);v.setPadding(0,dp(4),0,dp(4));
   if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);box.addView(v);return v;
 }
 void card(String s){
   box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(17),dp(12),dp(17),dp(15));box.setBackground(bg(Color.WHITE,19));
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);page.addView(box,p);text(s,19,ink,true);
 }
 void button(String s,Runnable r,boolean primary){
   Button v=new Button(this);v.setText(s);v.setTextSize(15);v.setAllCaps(false);v.setTextColor(primary?Color.WHITE:green);
   v.setBackground(bg(primary?green:0xffe3f4ef,14));v.setOnClickListener(x->{try{r.run();}catch(Exception e){b.last="系统未能打开此选项";}refresh();});
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(46));p.topMargin=dp(9);box.addView(v,p);
 }
 protected void onCreate(Bundle state){
   super.onCreate(state);b=(Bridge)getApplication();
   ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xffeff4f3);page=new LinearLayout(this);page.setOrientation(1);scroll.addView(page);
   scroll.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());page.setPadding(dp(18)+a.left,dp(18)+a.top,dp(28)+a.right,dp(30)+a.bottom);return i;});
   scroll.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
   box=page;text("Visor CN",28,ink,true);
   header=text("",15,green,true);detail=text("",14,dim,false);
   card("眼镜连接");text("通过 Visor 接收语音指令、提供高德工具并检查佩戴状态。",14,dim,false);
   button("连接 Visor 并授权",()->startActivityForResult(new Intent(Bridge.KIT+"action.REQUEST_SCOPES").setPackage(Bridge.VIS)
       .putExtra(Bridge.KIT+"extra.SCOPES",new String[]{"state","voice","assistant"}),7),true);
   button("试听中文 · 不读真实消息",()->{
     Bundle e=new Bundle();e.putCharSequence(Notification.EXTRA_TITLE,"测试助手");e.putCharSequence(Notification.EXTRA_TEXT,"眼镜中文播报测试。");
     String line=Wx.preview(e);
     if(!"微信，测试助手，眼镜中文播报测试。".equals(line)){b.last="通知解析异常";return;}
     b.testSample(line);
   },false);
   button("测试高德 · 北京南站",()->b.open(this,Rules.place("高德导航，去北京南站。")),false);
   card("微信朗读");text("试说「Hey Meta，读微信」。仅读取通知栏中最新一条微信预览，不保存正文。",14,dim,false);
   wx=text("",14,green,true);
   button("管理通知使用权",()->{
     Intent i=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,new ComponentName(this,Wx.class).flattenToString());
     try{startActivity(i);}catch(Exception e){startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
   },false);
   button("朗读最新微信",()->{if(b.wx!=null)b.wx.read();else b.last="请先授予通知使用权";},false);
   auto=new Switch(this);auto.setText("新消息自动朗读");auto.setTextColor(ink);auto.setTextSize(16);auto.setMinimumHeight(dp(54));box.addView(auto);
   auto.setChecked(b.prefs.getBoolean("auto",false));auto.setOnCheckedChangeListener((x,c)->b.prefs.edit().putBoolean("auto",c).apply());
   text("自动朗读遵循手机勿扰，仅在 Visor 确认佩戴且眼镜是媒体输出时启用。手动朗读可读出勿扰期间的通知。",13,dim,false);
   card("高德导航");text("试说「Hey Meta，高德导航，去北京南站」。在高德中确认地点和路线。",14,dim,false);map=text("",14,green,true);
   EditText input=new EditText(this);input.setHint("输入测试目的地");input.setTextSize(16);input.setTextColor(ink);input.setSingleLine();box.addView(input);
   button("打开高德规划路线",()->b.open(this,Rules.place(input.getText().toString())),true);
   button("允许锁屏时发送路线通知",()->requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2),false);
   button("检查接口 · 不启动导航",()->{b.hello();b.last=b.resolvable()?"高德关键字路线接口可用":"未找到高德";},false);
   box=page;text("  1.4.1   /   Visor Kit 0.1.3   ·   无网络权限",12,dim,false);setContentView(scroll);
 }
 void refresh(){
   b.route();
   header.setText(b.status+"   ·   "+(b.connected?(b.worn?"已佩戴":"已连接，未确认佩戴"):"眼镜状态待确认"));
   detail.setText(b.output+"  /  "+b.synthesis+"\n"+b.last);
   wx.setText(b.wx==null?"尚未连接系统通知":b.wx.latest()==null?"已授权 · 暂无微信通知":"已授权 · 检测到微信通知");
   map.setText((b.resolvable()?"高德已安装":"未检测到高德")+(b.tools?" · 工具已提交":" · 工具待连接")+(b.nm.areNotificationsEnabled()?" · 可发通知":" · 通知未开启"));
 }
 final Runnable tick=new Runnable(){public void run(){refresh();b.h.postDelayed(this,1500);}};
 protected void onResume(){super.onResume();b.active=true;b.connect();b.hello();tick.run();}
 protected void onPause(){b.h.removeCallbacks(tick);b.active=false;super.onPause();}
 protected void onActivityResult(int r,int code,Intent data){super.onActivityResult(r,code,data);if(r==7)b.hello();}
}
