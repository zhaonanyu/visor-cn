package cn.local.visorlink;
import java.util.Locale;

final class Rules {
 static String clean(String v) {
   return v==null ? "" : v.replaceAll("[\\p{Cc}\\p{Cf}\\s]+"," ").trim();
 }
 static String place(String input) {
   String x=clean(input).replaceFirst("^(?:用)?高德(?:地图)?导航[，,。:：\\s]*","")
     .replaceFirst("^(?:去|到|前往|带我去|带我到)\\s*","").replaceFirst("[。？！.!?,，]+$","").trim();
   return x.length()>96 || x.matches(".*(?:[:/\\\\]|://).*") ? "" : x;
 }
 static String preview(String title, String body) {
   String t=clean(title), b=clean(body);
   if (b.isEmpty()||b.matches(".*(?:语音通话中|视频通话中|正在运行|正在使用麦克风|已在电脑登录).*")) return "";
   if (b.matches(".*(?:验证码|动态码|校验码|登录码|一次性密码|(?i:OTP|verification code)).*")) return "微信收到验证消息，内容已隐藏。";
   if (b.matches(".*(?:你收到|你有|收到一条新消息|新消息请查看).{0,8}条?.{0,3}消息[。！!]*")) return "有新的微信消息，通知未显示详情。";
   String x="微信，"+(t.isEmpty()||t.equals("微信")||b.startsWith(t+"：") ? "" : t+"，")+b;
   return x.codePointCount(0,x.length())>160 ? x.substring(0,x.offsetByCodePoints(0,160))+"，其余请在手机查看。" : x;
 }
 static boolean meta(String name) {
   String n=clean(name).toLowerCase(Locale.ROOT);
   return n.startsWith("rb meta")||n.contains("ray-ban meta")||n.contains("ray ban meta");
 }
}
