package br.com.meucontrole.medicamentos;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
 WebView web;
 ValueCallback<Uri[]> chooser;
 String pendingExport;
 boolean askExactAfterNotification=false;
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().setStatusBarColor(0xff7657e8);
  getWindow().setNavigationBarColor(0xff7657e8);
  AlarmReceiver.channel(this);
  web=new WebView(this); setContentView(web);
  WebSettings w=web.getSettings(); w.setJavaScriptEnabled(true); w.setDomStorageEnabled(true);
  w.setAllowFileAccess(false); w.setAllowContentAccess(true);
  w.setAllowFileAccessFromFileURLs(false); w.setAllowUniversalAccessFromFileURLs(false);
  w.setBlockNetworkLoads(true);
  web.addJavascriptInterface(new Bridge(),"Android");
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
   @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    String u=r.getUrl().toString();
    if(u.startsWith("file:///android_asset/")) return null;
    return new WebResourceResponse("text/plain","UTF-8",new java.io.ByteArrayInputStream(new byte[0]));
   }
  });
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> c,FileChooserParams p){
    if(chooser!=null)chooser.onReceiveValue(null);chooser=c;
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);
    try{startActivityForResult(i,101);return true;}catch(Exception e){chooser.onReceiveValue(null);chooser=null;return false;}
   }
  });
  web.loadUrl("file:///android_asset/index.html");
 }
 @Override protected void onResume(){super.onResume();AlarmReceiver.schedule(this);if(web!=null)web.evaluateJavascript("typeof refreshAlarmStatus==='function'&&refreshAlarmStatus()",null);}
 void exact(){
  if(Build.VERSION.SDK_INT>=31&&!AlarmReceiver.exact(this)){
   try{startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}catch(Exception e){Toast.makeText(this,"Autorize alarmes nas configurações do Android.",Toast.LENGTH_LONG).show();}
  }else if(!AlarmReceiver.notifications(this)){
   startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
  }
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==102){exact();if(web!=null)web.evaluateJavascript("refreshAlarmStatus()",null);}}
 class Bridge {
  @JavascriptInterface public String load(){return AlarmReceiver.data(MainActivity.this);}
  @JavascriptInterface public void save(String s){
   if(s==null||s.length()>2000000)return;
   try{new org.json.JSONObject(s);getSharedPreferences("private_data",MODE_PRIVATE).edit().putString("data",s).commit();AlarmReceiver.schedule(MainActivity.this);}catch(Exception ignored){}
  }
  @JavascriptInterface public String status(){return AlarmReceiver.notifications(MainActivity.this)&&AlarmReceiver.exact(MainActivity.this)?"Permissões concedidas. Teste o som com a tela bloqueada.":"Permissões necessárias: "+(!AlarmReceiver.notifications(MainActivity.this)?"notificações; ":"")+(!AlarmReceiver.exact(MainActivity.this)?"alarmes exatos.":"");}
  @JavascriptInterface public void permissions(){runOnUiThread(()->{
   if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},102);else exact();
  });}
  @JavascriptInterface public String soundName(){return getSharedPreferences("private_data",MODE_PRIVATE).getString("sound_name","Som padrão do Android");}
  @JavascriptInterface public void chooseSound(){runOnUiThread(()->{
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);
   i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
   try{startActivityForResult(i,104);}catch(Exception e){Toast.makeText(MainActivity.this,"Não foi possível abrir o seletor de áudio.",Toast.LENGTH_LONG).show();}
  });}
  @JavascriptInterface public void resetSound(){runOnUiThread(()->{
   AlarmReceiver.changeSound(MainActivity.this,null,"Som padrão do Android");
   web.evaluateJavascript("refreshAlarmStatus()",null);
  });}
  @JavascriptInterface public void soundSettings(){runOnUiThread(()->{
   startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,AlarmReceiver.channelId(MainActivity.this)));
  });}
  @JavascriptInterface public void test(){runOnUiThread(()->{
   if(!AlarmReceiver.exact(MainActivity.this)||!AlarmReceiver.notifications(MainActivity.this)){Toast.makeText(MainActivity.this,"Autorize alarmes e notificações primeiro.",Toast.LENGTH_LONG).show();return;}
   AlarmReceiver.test(MainActivity.this);Toast.makeText(MainActivity.this,"Teste programado em 15 segundos.",Toast.LENGTH_LONG).show();
  });}
  @JavascriptInterface public void exportBackup(String s){if(s==null||s.length()>2200000)return;runOnUiThread(()->{
   pendingExport=s;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"backup-meu-controle.json");startActivityForResult(i,103);
  });}
 }
 @Override protected void onActivityResult(int r,int c,Intent d){
  super.onActivityResult(r,c,d);
  if(r==101&&chooser!=null){chooser.onReceiveValue(c==RESULT_OK&&d!=null&&d.getData()!=null?new Uri[]{d.getData()}:null);chooser=null;}
  if(r==104&&c==RESULT_OK&&d!=null&&d.getData()!=null){
   Uri uri=d.getData();
   try{
    getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null||in.read()==-1)throw new java.io.IOException("Áudio vazio");}
    String name="Áudio personalizado";
    try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)name=cursor.getString(0);}
    AlarmReceiver.changeSound(this,uri,name);
    Toast.makeText(this,"Som salvo. Faça o teste de alarme.",Toast.LENGTH_LONG).show();
   }catch(Exception e){Toast.makeText(this,"Não foi possível usar este áudio. Escolha um arquivo local.",Toast.LENGTH_LONG).show();}
   web.evaluateJavascript("refreshAlarmStatus()",null);
  }
  if(r==103){if(c==RESULT_OK&&d!=null&&pendingExport!=null){try(OutputStream o=getContentResolver().openOutputStream(d.getData())){o.write(pendingExport.getBytes(StandardCharsets.UTF_8));Toast.makeText(this,"Backup salvo.",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Não foi possível salvar.",Toast.LENGTH_LONG).show();}}pendingExport=null;}
 }
}
