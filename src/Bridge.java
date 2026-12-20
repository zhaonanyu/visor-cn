package cn.local.visorlink;
import android.app.*;
import android.os.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.speech.tts.*;
import java.util.*;
import org.json.*;
import com.macedonga.visor.kit.ipc.*;

public final class Bridge extends Application implements ServiceConnection {
 static final String VIS="com.macedonga.visor", KIT=VIS+".kit.", MAP="com.autonavi.minimap", WX="com.tencent.mm";
 static final AudioAttributes MEDIA=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
 final Handler h=new Handler(Looper.getMainLooper());
 SharedPreferences prefs;
 AudioManager audio;
 NotificationManager nm;
 TextToSpeech tts;
 IKitSession session;
 Wx wx;
 boolean ready, tools, active, bound, connected, worn, voice;
 String status="正在连接 Visor", last="尚未测试", synthesis="初始化中";
 int generation;
 long seq=50;
 final Map<Long,Runnable> replies=new HashMap<>();
 final Runnable reconnect=()->connect();
 public void onCreate(){
   super.onCreate();
   prefs=getSharedPreferences("options",0); audio=getSystemService(AudioManager.class); nm=getSystemService(NotificationManager.class);
   nm.createNotificationChannel(new NotificationChannel("route","高德路线",NotificationManager.IMPORTANCE_DEFAULT));
   audio.registerAudioDeviceCallback(new AudioDeviceCallback(){
     public void onAudioDevicesRemoved(AudioDeviceInfo[] ds){if(tts!=null)for(AudioDeviceInfo d:ds)if(d.getType()==8 || d.getType()==26)tts.stop();}
   },h);
   initSpeech();
   connect();
 }
 void initSpeech(){
   if(tts!=null)tts.shutdown();
   ready=false;
   synthesis="正在检查离线中文语音";
   tts=new TextToSpeech(this,result->h.post(()->{
     if(result!=TextToSpeech.SUCCESS){synthesis="OPPO 语音未就绪";return;}
     tts.setAudioAttributes(MEDIA);
     int code=tts.setLanguage(Locale.SIMPLIFIED_CHINESE);
     android.speech.tts.Voice v=tts.getVoice();
     Set<android.speech.tts.Voice> vs=tts.getVoices();
     String locale=v==null?"无音色":v.getLocale().toString()+(v.isNetworkConnectionRequired()?" 联网":" 离线");
     ready=code>=0 && v!=null && !v.isNetworkConnectionRequired() && chinese(v);
     if(!ready&&vs!=null)for(android.speech.tts.Voice s:vs){
       if(chinese(s)&&!s.isNetworkConnectionRequired()&&tts.setVoice(s)==0){ready=true;break;}
     }
     synthesis=ready?"离线中文已就绪":"OPPO 语音 "+code+" · "+locale+" · "+(vs==null?0:vs.size())+" 个音色";
     if(!ready)last="请检查 OPPO 离线中文语音";
     tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
       public void onStart(String id){h.post(()->{if(!route())tts.stop();else last="正在朗读";});}
       public void onDone(String id){h.post(()->last="中文语音播放完成");}
       public void onError(String id){h.post(()->last="语音合成失败，请检查系统语音引擎");}
     });
   }),"com.oplus.ttsaccessibilityengine");
 }
 boolean chinese(android.speech.tts.Voice v){
   return v.getLocale().getLanguage().matches("zh|zho|cmn|chi|chn");
 }
 void testSample(String text){
   if(ready){speak(text);return;}
   if(!route()){last=output;return;}
   if(!voice||!connected||!worn){last="请先连接 Visor 并佩戴眼镜";return;}
   try{
     long key=++seq;
     replies.put(key,()->last="眼镜确认播放测试句");
     h.postDelayed(()->{if(replies.remove(key)!=null)last="眼镜未确认播放";},18000);
     last="正在试听眼镜内置语音";
     session.call(key,"voice.speak",new JSONObject().put("text",text).toString());
   }catch(Exception ex){last="眼镜试听失败";}
 }
 String output="未连接眼镜";
 boolean route(){
   try{
     List<AudioDeviceInfo> list=audio.getAudioDevicesForAttributes(MEDIA);
     if(list.size()!=1){output="未找到独立媒体输出";return false;}
     AudioDeviceInfo d=list.get(0);
     boolean bt=d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET;
     if(!bt){output="请将媒体音频切至眼镜";return false;}
     boolean ok=Rules.meta(d.getProductName().toString());
     if(!ok)for(AudioDeviceInfo dev:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
       if(dev.getType()==d.getType()&&dev.getId()==d.getId()&&Rules.meta(dev.getProductName().toString()))ok=true;
     }
     output=ok?"Ray-Ban Meta":"未识别的蓝牙设备";
     return ok;
   }catch(Exception e){output="无法确认媒体输出";return false;}
 }
 boolean speak(String text){
   if(!route()){last=output;return false;}
   if(!ready){last=synthesis;return false;}
   if(audio.getMode()!=AudioManager.MODE_NORMAL){last="通话中，未播报";return false;}
   if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"local-"+(++seq))!=TextToSpeech.SUCCESS){last="朗读失败";return false;}
   last="已交给中文语音引擎";return true;
 }
 void connect(){
   h.removeCallbacks(reconnect);
   if(bound)return;
   try{bound=bindService(new Intent(KIT+"action.BIND").setPackage(VIS),this,BIND_AUTO_CREATE);}
   catch(Exception e){bound=false;}
   if(!bound){status="请安装或启动 Visor";h.postDelayed(reconnect,15000);}
 }
 void reset(){
   ++generation;replies.clear(); tools=voice=connected=worn=false;
   try{if(session!=null)session.close();}catch(Exception ignored){}
   session=null;
 }
 public void onBindingDied(ComponentName n){reset();if(bound)unbindService(this);bound=false;h.postDelayed(reconnect,1500);}
 public void onServiceDisconnected(ComponentName n){reset();status="Visor 暂时断开";}
 public void onServiceConnected(ComponentName n,IBinder b){
   reset(); int g=generation;
   try{
     session=IKitService.Stub.asInterface(b).open(new IKitClient.Stub(){
       void dispatch(long id,String data,int type){h.post(()->{if(g==generation)receive(id,data,type);});}
       public void result(long id,String s){dispatch(id,s,0);}
       public void failure(long id,String s){dispatch(id,s,1);}
       public void event(long id,String s){dispatch(id,s,2);}
       public void ended(long id,String s){dispatch(id,s,3);}
     });
     hello();
   }catch(Exception e){status="Visor 连接失败";}
 }
 void hello(){
   if(session==null){status="等待 Visor 连接";connect();return;}
   try{session.call(1,"kit.hello","{\"protocol\":1,\"kit\":\"0.1.3\"}");}
   catch(Exception ex){status="无法读取 Visor 状态";}
 }
 static boolean granted(JSONArray a,String s){if(a!=null)for(int i=0;i<a.length();i++)if(s.equals(a.optString(i)))return true;return false;}
 static final String OFFER="{\"tools\":[{\"name\":\"amap_navigation\",\"description\":\"用户明确要求高德、AMap 或高德导航时，优先用此工具规划驾车路线，不能用通用 directions 替代。只传用户说出的目的地。\",\"schema\":{\"type\":\"object\",\"properties\":{\"destination\":{\"type\":\"string\",\"description\":\"目的地名称或地址\"}},\"required\":[\"destination\"],\"additionalProperties\":false}}]}";
 void receive(long id,String raw,int kind){
   try{
     if(kind==1||kind==3){
       replies.remove(id);
       if(id==2){tools=false;status="导航工具连接失败，请重新授权";}
       if(id==3){connected=worn=false;}
       if(id==1)status="Visor 握手失败";
       if(id>=50)last="Visor 请求已结束";
       return;
     }
     if(id>=50){Runnable r=replies.remove(id);if(r!=null)r.run();return;}
     JSONObject o=new JSONObject(raw);
     if(id==1){
       JSONArray a=o.optJSONArray("granted");
       voice=granted(a,"voice");
       boolean ok=granted(a,"assistant");
       status="Visor "+o.optString("visor")+" · "+(voice&&ok?"已授权":"等待授权");
       if(ok&&!tools){
         JSONObject offer=new JSONObject(OFFER);
         offer.getJSONArray("tools").put(new JSONObject().put("name","wechat_read_local")
           .put("description","仅当佩戴者本人明确要求朗读微信或最近一条微信时，优先调用这个工具，不要用 messages。由手机直接播放，不向你返回内容。只简短确认，禁止重复调用。")
           .put("schema",new JSONObject().put("type","object").put("properties",new JSONObject()).put("additionalProperties",false)));
         session.subscribe(2,"assistant.tools",offer.toString());tools=true;
       }
       if(granted(a,"state")){session.unsubscribe(3);session.subscribe(3,"glasses.status","{}");}
     }else if(id==3){connected="connected".equals(o.optString("link"));worn=o.optBoolean("worn",false);}
     else if(id==2&&kind==2 && "wechat_read_local".equals(o.optString("tool"))){
       last="收到 Visor 微信朗读指令";
       String why=wx==null?"请打开助手的通知使用权。":!connected||!worn?"请先佩戴眼镜。":!route()?"请切换至眼镜音频。":!ready?"请检查离线中文语音。":"";
       if(!why.isEmpty())last=why;
       if(why.isEmpty()){
         last="即将本地朗读";
         h.postDelayed(()->{
           if(wx==null||!connected||!worn||!route())return;
           if(wx.latest()==null)speak("当前没有微信通知。");else wx.read();
         },3500);
       }
       session.call(++seq,"assistant.tools.answer",new JSONObject().put("call",o.getString("id"))
         .put("text",why.isEmpty()?"已交由手机本地播报，只答好的。":why).put("error",!why.isEmpty()).toString());
     }
     else if(id==2&&kind==2 && "amap_navigation".equals(o.optString("tool"))){
       JSONObject args=o.optJSONObject("arguments");
       String p=Rules.place(args==null?"":args.optString("destination",""));
       String result=plan(p);
       last="高德语音工具 · "+result;
       session.call(++seq,"assistant.tools.answer",new JSONObject().put("call",o.getString("id")).put("text",result).put("error",p.isEmpty()).toString());
     }
   }catch(Exception e){last="扩展调用未完成";if(id==1)status="请重新连接 Visor";}
 }
 Intent routeIntent(String p){
   Uri u=new Uri.Builder().scheme("androidamap").authority("keywordNavi").appendQueryParameter("sourceApplication","VisorCN")
    .appendQueryParameter("keyword",p).appendQueryParameter("style","0").build();
   return new Intent(Intent.ACTION_VIEW,u).setPackage(MAP).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
 }
 boolean resolvable(){return routeIntent("北京南站").resolveActivity(getPackageManager())!=null;}
 void open(Activity a,String p){
   if(p.isEmpty()){last="请填写目的地";return;}
   try{a.startActivity(routeIntent(p));last="已请求高德规划路线";}catch(Exception e){last="未能打开高德地图";}
 }
 String plan(String place){
   if(place.isEmpty())return "请说出目的地。";
   if(!resolvable())return "未找到高德地图。";
   if(active&&!getSystemService(KeyguardManager.class).isKeyguardLocked()){
     try{startActivity(routeIntent(place));return "已请求高德规划路线，请在手机确认。";}catch(Exception ignored){}
   }
   if(!nm.areNotificationsEnabled())return "请先允许 Visor 助手发送路线通知。";
   PendingIntent pi=PendingIntent.getActivity(this,10,routeIntent(place),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_CANCEL_CURRENT);
   nm.notify(10,new Notification.Builder(this,"route").setSmallIcon(R.drawable.icon).setContentTitle("高德地图 · 点击规划路线")
    .setContentText(place).setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true).setTimeoutAfter(300000).setContentIntent(pi).build());
   last="已生成高德路线通知";return "请点手机的高德路线通知确认。";
 }
 void reply(String id,String text,Runnable next)throws Exception{
   long key=++seq;
   replies.put(key,next);h.postDelayed(()->replies.remove(key),7000);
   session.call(key,"voice.reply",new JSONObject().put("request",id).put("text",text).put("listen",false).toString());
 }
}
