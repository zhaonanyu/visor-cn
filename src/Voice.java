package cn.local.visorlink;
import android.app.*;
import android.os.*;
import org.json.*;

public final class Voice extends Activity {
 Bridge b;
 int attempts;
 protected void onCreate(Bundle state){
   super.onCreate(state);b=(Bridge)getApplication();
   if(!(Bridge.KIT+"action.VOICE").equals(getIntent().getAction())){finish();return;}
   b.h.postDelayed(this::finish,9000);handle();
 }
 void handle(){
   if(isFinishing()||isDestroyed())return;
   if(b.session==null||!b.voice){if(++attempts<30)b.h.postDelayed(this::handle,150);else finish();return;}
   try{
     String raw=getIntent().getStringExtra(Bridge.KIT+"extra.VOICE_REQUEST");
     if(raw==null||raw.length()>4096){finish();return;}
     JSONObject o=new JSONObject(raw);
     String id=o.getString("id"), phrase=o.getString("phrase"), question=o.getString("text");
     boolean nav=phrase.contains("高德");
     String place=Rules.place(question);
     boolean read=phrase.contains("微信");
     if(!nav&&!read){finish();return;}
     String msg=nav?(place.isEmpty()?"请说高德导航，停顿后说目的地。":"正在请求高德规划路线。"):"好的。";
     // Act only after Visor accepts this outstanding voice request for our package.
     b.reply(id,msg,()->{
       if(isFinishing()||isDestroyed())return;
       if(nav&&!place.isEmpty()){
         if(getSystemService(KeyguardManager.class).isKeyguardLocked())b.plan(place);else b.open(this,place);
       }else if(read){
         Bridge app=b;
         app.h.postDelayed(()->{
           if(!app.connected||!app.worn){app.last="请戴好眼镜后重试";return;}
           if(app.wx==null)app.speak("请先允许助手读取通知。");
           else if(app.wx.latest()==null)app.speak("当前没有微信通知。");
           else app.wx.read();
         },2100);
       }
       finish();
     });
   }catch(Exception e){finish();}
 }
}
