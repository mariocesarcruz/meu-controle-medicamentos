package br.com.meucontrole.medicamentos;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.Build;
import android.net.Uri;
import org.json.*;
import java.time.*;
import java.util.*;

public class AlarmReceiver extends BroadcastReceiver {
 static final String CHANNEL="lembretes_v1", FIRE="br.com.meucontrole.ALARM", TEST="br.com.meucontrole.TEST";
 static String data(Context c){return c.getSharedPreferences("private_data",0).getString("data","{\"meds\":[],\"logs\":[]}");}
 static AlarmManager manager(Context c){return (AlarmManager)c.getSystemService(Context.ALARM_SERVICE);}
 static boolean exact(Context c){return Build.VERSION.SDK_INT<31||manager(c).canScheduleExactAlarms();}
 static String channelId(Context c){return c.getSharedPreferences("private_data",0).getString("sound_channel",CHANNEL);}
 static void changeSound(Context c,Uri uri,String name){
  android.content.SharedPreferences prefs=c.getSharedPreferences("private_data",0);
  String old=channelId(c),id="lembretes_"+UUID.randomUUID().toString();
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  NotificationChannel prev=nm.getNotificationChannel(old);
  int importance=prev==null?NotificationManager.IMPORTANCE_HIGH:prev.getImportance();
  NotificationChannel ch=new NotificationChannel(id,"Alarmes de medicamentos",importance);
  ch.setSound(uri==null?RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM):uri,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
  ch.enableVibration(prev==null||prev.shouldVibrate());ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
  nm.createNotificationChannel(ch);
  if(!prefs.edit().putString("sound_channel",id).putString("sound_name",name).commit())throw new IllegalStateException("Falha ao salvar");
  nm.deleteNotificationChannel(old);
 }
 static boolean notifications(Context c){NotificationManager n=c.getSystemService(NotificationManager.class);NotificationChannel ch=n.getNotificationChannel(channelId(c));return n.areNotificationsEnabled()&&(ch==null||ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);}
 static void channel(Context c){
  if(c.getSystemService(NotificationManager.class).getNotificationChannel(channelId(c))!=null)return;
  NotificationChannel ch=new NotificationChannel(channelId(c),"Alarmes de medicamentos",NotificationManager.IMPORTANCE_HIGH);
  ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());ch.enableVibration(true);ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
  c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
 }
 static PendingIntent open(Context c){return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static PendingIntent pending(Context c,String action,int code,long at){return PendingIntent.getBroadcast(c,code,new Intent(c,AlarmReceiver.class).setAction(action).putExtra("at",at),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static long next(Context c,long after){
  long best=Long.MAX_VALUE;
  try{
   JSONObject obj=new JSONObject(data(c));JSONArray meds=obj.optJSONArray("meds"),logs=obj.optJSONArray("logs");if(meds==null)return best;
   Set<String> done=new HashSet<>();if(logs!=null)for(int i=0;i<logs.length();i++){JSONObject l=logs.optJSONObject(i);if(l!=null)done.add(l.optString("key"));}
   ZoneId zone=ZoneId.systemDefault();LocalDate today=Instant.ofEpochMilli(after).atZone(zone).toLocalDate();
   for(int i=0;i<meds.length();i++){try{
    JSONObject m=meds.getJSONObject(i);if(!m.optBoolean("active"))continue;
    LocalDate start=LocalDate.parse(m.getString("start")),day=today.isBefore(start)?start:today;
    String e=m.optString("end","");LocalDate end=e.isEmpty()?LocalDate.MAX:LocalDate.parse(e);
    JSONArray days=m.getJSONArray("days"),times=m.getJSONArray("times");
    for(int j=0;j<15&&!day.isAfter(end);j++,day=day.plusDays(1)){
     boolean selected=false;int dow=day.getDayOfWeek().getValue()%7;for(int k=0;k<days.length();k++)if(days.optInt(k,-1)==dow)selected=true;
     if(!selected)continue;
     for(int k=0;k<times.length();k++){String time=times.getString(k);long at=day.atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli();
      if(at>after&&at<best&&!done.contains(m.optString("id")+"|"+day+"|"+time))best=at;
     }
    }
   }catch(Exception ignored){}}
  }catch(Exception ignored){}
  return best;
 }
 static synchronized void schedule(Context c){
  AlarmManager am=manager(c);PendingIntent p=pending(c,FIRE,1,0);am.cancel(p);
  if(!exact(c))return;long at=next(c,System.currentTimeMillis());if(at==Long.MAX_VALUE)return;
  try{am.setAlarmClock(new AlarmManager.AlarmClockInfo(at,open(c)),pending(c,FIRE,1,at));}catch(SecurityException ignored){}
 }
 static void test(Context c){long at=System.currentTimeMillis()+15000;try{manager(c).setAlarmClock(new AlarmManager.AlarmClockInfo(at,open(c)),pending(c,TEST,2,at));}catch(SecurityException ignored){}}
 static void notify(Context c,boolean test){
  channel(c);if(!notifications(c))return;
  Notification n=new Notification.Builder(c,channelId(c)).setSmallIcon(R.drawable.ic_alarm).setContentTitle(test?"Teste de alarme":"Lembrete de medicamento").setContentText(test?"Seu alarme de teste disparou.":"Confira seus horários e a prescrição no aplicativo.").setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open(c)).setAutoCancel(true).build();
  c.getSystemService(NotificationManager.class).notify(test?2:1,n);
 }
 @Override public void onReceive(Context c,Intent i){
  String a=i.getAction();
  if(TEST.equals(a)){notify(c,true);return;}
  if(FIRE.equals(a)){notify(c,false);}
  schedule(c);
 }
}
