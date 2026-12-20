package cn.local.visorlink;
import android.app.*;
import android.os.*;
import android.service.notification.*;
import java.util.*;

public final class Wx extends NotificationListenerService {
 Bridge b;
 String seenKey="";
 long seenAt;
 final Handler handler=new Handler(Looper.getMainLooper());
 final Runnable autoRead=()->{
   if(b==null||b.wx!=this||!b.prefs.getBoolean("auto",false)||!b.connected||!b.worn||!b.route())return;
   try{StatusBarNotification[] rows=getActiveNotifications(new String[]{seenKey});
     if(rows!=null&&rows.length==1&&allowed(rows[0])){
       String txt=extract(rows[0]);if(!txt.isEmpty())b.speak(txt);
     }
   }catch(Exception ignored){}
 };
 public void onListenerConnected(){b=(Bridge)getApplication();b.wx=this;b.connect();b.hello();}
 public void onListenerDisconnected(){if(b!=null&&b.wx==this)b.wx=null;handler.removeCallbacks(autoRead);}
 public void onDestroy(){onListenerDisconnected();super.onDestroy();}
 boolean relevant(StatusBarNotification n){
   return n!=null&&Bridge.WX.equals(n.getPackageName())&&!n.isOngoing()&&(n.getNotification().flags&Notification.FLAG_GROUP_SUMMARY)==0;
 }
 boolean allowed(StatusBarNotification n){
   Ranking r=new Ranking();
   return relevant(n)&&getCurrentRanking().getRanking(n.getKey(),r)&&r.matchesInterruptionFilter()&&r.getImportance()>=3;
 }
 String extract(StatusBarNotification n){
   if(!relevant(n))return "";
   return preview(n.getNotification().extras);
 }
 static String preview(Bundle e){
   if(e==null)return "";
   CharSequence t=e.getCharSequence(Notification.EXTRA_TITLE,"");
   CharSequence s=e.getCharSequence(Notification.EXTRA_BIG_TEXT,"");
   if(s.length()==0)s=e.getCharSequence(Notification.EXTRA_TEXT,"");
   if(s.length()==0){CharSequence[] lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);if(lines!=null&&lines.length>0)s=lines[lines.length-1];}
   return Rules.preview(t.toString(),s==null?"":s.toString());
 }
 public void onNotificationPosted(StatusBarNotification n){
   if(!relevant(n)||b==null||!b.prefs.getBoolean("auto",false))return;
   if(!allowed(n)){b.last="本条已按勿扰或静默规则跳过";return;}
   if(!b.connected||!b.worn||!b.route()){b.last="未确认佩戴与音频，已跳过";return;}
   if(seenAt==n.getPostTime()&&seenKey.equals(n.getKey()))return;
   seenAt=n.getPostTime();seenKey=n.getKey();handler.removeCallbacks(autoRead);handler.postDelayed(autoRead,500);
 }
 StatusBarNotification latest(){
   try{StatusBarNotification[] a=getActiveNotifications();
     StatusBarNotification best=null;
     if(a!=null)for(StatusBarNotification n:a)if(relevant(n)&&(best==null||n.getPostTime()>best.getPostTime()))best=n;
     return best;
   }catch(Exception e){return null;}
 }
 void read(){
   StatusBarNotification n=latest();
   if(n==null){b.last="没有可读的微信通知";return;}
   String s=extract(n);
   if(s.isEmpty()){b.last="未找到可读正文";return;}
   b.speak(s);
 }
}
