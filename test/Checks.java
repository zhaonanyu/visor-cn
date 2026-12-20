package cn.local.visorlink;
class Checks {
 public static void main(String[] a) {
   assert Rules.place("高德导航，去北京南站。").equals("北京南站");
   assert Rules.place("用高德导航 到 北京站").equals("北京站");
   assert Rules.place("高德导航").isEmpty();
   assert Rules.place("https://example.com").isEmpty();
   assert Rules.place("海淀区 A&B 园区").equals("海淀区 A&B 园区");
   assert Rules.preview("小明","测试一下").equals("微信，小明，测试一下");
   assert !Rules.preview("测试","验证码 123456").contains("123456");
   assert Rules.preview("微信","你收到了1条消息").contains("未显示");
   assert Rules.preview("微信","").isEmpty();
   assert Rules.meta("RB Meta 0000")&&!Rules.meta("Speaker")&&!Rules.meta("AirPods");
   assert Rules.preview("群聊","好".repeat(300)).length()<180;
   System.out.println("Rules OK, 11 checks");
 }
}
