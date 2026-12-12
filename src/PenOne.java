package local.pad.penprobe;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import rikka.shizuku.Shizuku;

// One-tap pen mode: connect Shizuku, pick an app (favourites or search), pick portrait/landscape, start.
// The session ends when the app leaves the foreground (or when the user stops it). Sampling stays off.
public class PenOne extends Activity {
 static final String DEFAULT_FAVS="net.huanci.hsjpro,com.miui.creation";
 static final String PREFS="penone";
 static final String DEBUG_PREFS="local.pad.penprobe.Main";
 static final String SHIZUKU_PKG="moe.shizuku.privileged.api";
 IBinder service;boolean pendingStart;String pendPkg,pendLabel;boolean pendLandscape;
 TextView status,shizukuLine;EditText search;LinearLayout main,picker;GridView favGrid,allGrid;
 Shizuku.UserServiceArgs args;
 Handler handler=new Handler(Looper.getMainLooper());
 List<AppItem> all=new ArrayList<>();AppAdapter favAdapter,allAdapter;List<AppItem> favs=new ArrayList<>(),shown=new ArrayList<>();

 static final class AppItem{String pkg,label;Drawable icon;}

 int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
 SharedPreferences prefs(){return getSharedPreferences(PREFS,0);}
 void say(String s){status.setText(s);prefs().edit().putString("last",s).apply();}

 ServiceConnection connection=new ServiceConnection(){
  public void onServiceConnected(ComponentName c,IBinder b){
   service=b;
   if(pendingStart){pendingStart=false;startSession(pendPkg,pendLabel,pendLandscape);}
   else say("Shizuku 已连接");
  }
  public void onServiceDisconnected(ComponentName c){service=null;say("服务已断开，请再选一次应用");}
 };
 Shizuku.OnRequestPermissionResultListener listener=(req,res)->{
  if(req!=17||pendPkg==null)return;
  if(res==0)requestSession(pendPkg,pendLabel,pendLandscape);
  else{pendPkg=null;say("未授权 Shizuku。请允许本应用后再试。");}
 };

 String transact(int code,Parcel in)throws Exception{
  Parcel r=Parcel.obtain();
  try{service.transact(code,in,r,0);r.readException();return r.readString();}
  finally{r.recycle();}
 }

 // Entry point after the user picked an app and an orientation.
 void requestSession(String pkg,String label,boolean landscape){
  showMain();
  if(!Shizuku.pingBinder()){say("Shizuku 没有运行。请打开 Shizuku 点「启动」，回来后再选应用。");return;}
  if(Shizuku.checkSelfPermission()!=0){pendPkg=pkg;pendLabel=label;pendLandscape=landscape;say("请在弹出的 Shizuku 窗口中允许本应用。");Shizuku.requestPermission(17);return;}
  if(service==null||!service.isBinderAlive()){
   pendingStart=true;pendPkg=pkg;pendLabel=label;pendLandscape=landscape;
   say("正在连接 Shizuku…");Shizuku.bindUserService(args,connection);return;
  }
  startSession(pkg,label,landscape);
 }

 void startSession(String pkg,String label,boolean landscape){
  try{
   SharedPreferences dbg=getSharedPreferences(DEBUG_PREFS,0);
   int uid=getPackageManager().getApplicationInfo(pkg,0).uid;
   Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
   if(i==null){say("找不到这个应用的启动入口");return;}
   setRequestedOrientation(landscape?ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE:ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
   // Pen checks the actual display rotation before opening the input device.
   int mode=landscape?dbg.getInt("mode",6):prefs().getInt("modePortrait",0);
   int w=landscape?3200:2136,h=landscape?2136:3200;
   pendPkg=null;
   Parcel p=Parcel.obtain();String reply;
   try{
    p.writeInt(mode);p.writeInt(w);p.writeInt(h);p.writeInt(uid);
    p.writeInt(1);                       // compat: focused-window injection, foreground checked per event
    p.writeInt(1);                       // short-gap bridging on
    p.writeInt(dbg.getInt("zw",34));p.writeInt(dbg.getInt("zh",48));
    p.writeString(pkg);                  // only the chosen app
    p.writeInt(0);                       // no trial edge area for everyday use
    p.writeInt(landscape?1:0);           // screen orientation to lock
    reply=transact(1,p);
   }finally{p.recycle();}
   startActivity(i);
   showMain();
   say(label+" · "+(landscape?"横屏":"竖屏")+"\n"+reply+"\n切到该应用后稍等 2 秒再落笔。离开该应用即结束。");
  }catch(Throwable e){stopSession();showMain();say("启动失败："+Pen.msg(e));}
 }

 void refresh(){
  if(service==null||!service.isBinderAlive())return;
  Parcel p=Parcel.obtain(),r=Parcel.obtain();
  try{
   if(!service.transact(3,p,r,0))throw new IllegalStateException("服务版本不匹配");
   r.readException();say(r.readString());
   r.readInt();r.readInt();r.readInt();
   if(r.readInt()!=0&&hasWindowFocus())handler.postDelayed(tick,1000);
  }
  catch(Throwable e){say("状态读取失败："+Pen.msg(e));}
  finally{p.recycle();r.recycle();}
 }
 Runnable tick=this::refresh;
 void poll(){handler.removeCallbacks(tick);handler.postDelayed(tick,800);}

 void stopSession(){
  pendingStart=false;pendPkg=null;
  if(service==null){say("未连接，无需停止");return;}
  try{Parcel p=Parcel.obtain();try{say("已停止。\n"+transact(2,p));}finally{p.recycle();}}
  catch(Throwable e){say("停止失败："+Pen.msg(e));}
 }

 void checkShizuku(){
  boolean up=Shizuku.pingBinder();
  boolean granted=up&&Shizuku.checkSelfPermission()==0;
  shizukuLine.setText(!up?"Shizuku：未运行（点下方按钮打开）":!granted?"Shizuku：已运行，尚未授权本应用":"Shizuku：已就绪");
 }

 void showMain(){main.setVisibility(View.VISIBLE);picker.setVisibility(View.GONE);checkShizuku();}
 void showPicker(){
  main.setVisibility(View.GONE);picker.setVisibility(View.VISIBLE);
  search.setText("");refreshShown();
 }

 // ----- app list -----
 void loadApps(){
  PackageManager pm=getPackageManager();
  Intent in=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
  Set<String> seen=new HashSet<>();
  for(ResolveInfo ri:pm.queryIntentActivities(in,0)){
   String pkg=ri.activityInfo.packageName;
   if(pkg.equals(getPackageName())||!seen.add(pkg))continue;
   AppItem a=new AppItem();a.pkg=pkg;a.label=String.valueOf(ri.loadLabel(pm));a.icon=ri.loadIcon(pm);
   all.add(a);
  }
  Collections.sort(all,(x,y)->x.label.compareToIgnoreCase(y.label));
  favs.clear();
  for(String pkg:prefs().getString("favs",DEFAULT_FAVS).split(",")){
   for(AppItem a:all)if(a.pkg.equals(pkg)){favs.add(a);break;}
  }
 }
 void saveFavs(){
  StringBuilder b=new StringBuilder();
  for(AppItem a:favs){if(b.length()>0)b.append(',');b.append(a.pkg);}
  prefs().edit().putString("favs",b.toString()).apply();
 }
 void refreshShown(){
  String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
  shown.clear();
  if(!q.isEmpty())for(AppItem a:all)if(a.label.toLowerCase(Locale.ROOT).contains(q)||a.pkg.contains(q))shown.add(a);
  allAdapter.notifyDataSetChanged();
  favAdapter.notifyDataSetChanged();
  allGrid.setVisibility(q.isEmpty()?View.GONE:View.VISIBLE);
 }
 class AppAdapter extends BaseAdapter{
  final boolean fav;AppAdapter(boolean fav){this.fav=fav;}
  List<AppItem> list(){return fav?favs:shown;}
  public int getCount(){return list().size();}
  public Object getItem(int i){return list().get(i);}
  public long getItemId(int i){return i;}
  public View getView(int i,View v,ViewGroup parent){
   LinearLayout cell=new LinearLayout(PenOne.this);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);cell.setPadding(dp(6),dp(8),dp(6),dp(8));
   AppItem a=list().get(i);
   ImageView iv=new ImageView(PenOne.this);iv.setImageDrawable(a.icon);cell.addView(iv,new LinearLayout.LayoutParams(dp(56),dp(56)));
   TextView t=new TextView(PenOne.this);t.setText(a.label);t.setTextSize(13);t.setGravity(Gravity.CENTER);t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);
   cell.addView(t,new LinearLayout.LayoutParams(dp(92),-2));
   cell.setOnClickListener(x->chooseOrientation(a));
   cell.setOnLongClickListener(x->{
    if(fav){favs.remove(a);saveFavs();Toast.makeText(PenOne.this,"已从常用移除",Toast.LENGTH_SHORT).show();}
    else{
     if(favs.size()>=8){Toast.makeText(PenOne.this,"常用最多 8 个",Toast.LENGTH_SHORT).show();return true;}
     if(!favs.contains(a)){favs.add(a);saveFavs();Toast.makeText(PenOne.this,"已加入常用",Toast.LENGTH_SHORT).show();}
    }
    refreshShown();return true;
   });
   return cell;
  }
 }
 void chooseOrientation(AppItem a){
  new AlertDialog.Builder(this).setTitle(a.label).setMessage("选择启动方向，并按所选方向放置平板。")
   .setPositiveButton("横屏",(d,i)->requestSession(a.pkg,a.label,true))
   .setNeutralButton("竖屏",(d,i)->requestSession(a.pkg,a.label,false))
   .setNegativeButton("取消",null).show();
 }

 protected void onCreate(Bundle b){
  super.onCreate(b);
  args=new Shizuku.UserServiceArgs(new ComponentName(this,Pen.class)).daemon(false).processNameSuffix("pen").version(6);
  Shizuku.addRequestPermissionResultListener(listener);
  loadApps();
  allAdapter=new AppAdapter(false);favAdapter=new AppAdapter(true);

  ScrollView sv=new ScrollView(this);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(20),dp(24),dp(20),dp(20));root.setBackgroundColor(Color.WHITE);
  sv.addView(root);

  // ---- main panel
  main=new LinearLayout(this);main.setOrientation(LinearLayout.VERTICAL);root.addView(main);
  shizukuLine=new TextView(this);shizukuLine.setTextSize(15);main.addView(shizukuLine);
  Button openShizuku=new Button(this);openShizuku.setText("打开 Shizuku");openShizuku.setOnClickListener(v->{
   Intent i=getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
   if(i!=null)startActivity(i);else say("没有找到 Shizuku，请先安装");
  });
  main.addView(openShizuku);
  status=new TextView(this);status.setTextSize(16);status.setTextColor(0xff143957);main.addView(status);
  Button start=new Button(this);start.setText("开启笔模式");start.setTextSize(22);start.setOnClickListener(v->showPicker());
  main.addView(start,new LinearLayout.LayoutParams(-1,dp(120)));
  Button stop=new Button(this);stop.setText("停止");stop.setOnClickListener(v->stopSession());
  main.addView(stop,new LinearLayout.LayoutParams(-1,dp(68)));
  TextView hint=new TextView(this);
  hint.setText("仅在本次选择的应用内生效。请按所选方向放置平板；应用可能不支持强制旋转。");main.addView(hint);
  Button debug=new Button(this);debug.setText("调试与采样");debug.setOnClickListener(v->startActivity(new Intent(this,Main.class)));
  main.addView(debug);

  // ---- picker panel
  picker=new LinearLayout(this);picker.setOrientation(LinearLayout.VERTICAL);picker.setVisibility(View.GONE);root.addView(picker);
  Button back=new Button(this);back.setText("返回");back.setOnClickListener(v->showMain());picker.addView(back);
  TextView t1=new TextView(this);t1.setText("常用（长按可移除）");t1.setTextSize(14);picker.addView(t1);
  favGrid=new GridView(this);favGrid.setNumColumns(GridView.AUTO_FIT);favGrid.setColumnWidth(dp(96));favGrid.setAdapter(favAdapter);
  picker.addView(favGrid,new LinearLayout.LayoutParams(-1,dp(200)));
  TextView t2=new TextView(this);t2.setText("搜索其他应用（长按可加入常用）");t2.setTextSize(14);picker.addView(t2);
  search=new EditText(this);search.setSingleLine(true);search.setHint("输入应用名称或包名");
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int b,int c){}
   public void onTextChanged(CharSequence s,int a,int b,int c){refreshShown();}
   public void afterTextChanged(Editable s){}
  });
  picker.addView(search);
  allGrid=new GridView(this);allGrid.setNumColumns(GridView.AUTO_FIT);allGrid.setColumnWidth(dp(96));allGrid.setAdapter(allAdapter);
  allGrid.setVisibility(View.GONE);
  picker.addView(allGrid,new LinearLayout.LayoutParams(-1,dp(420)));

  setContentView(sv);
  String last=prefs().getString("last",null);
  say(last!=null?last:"把平板放好方向，点「开启笔模式」，再选择应用。");
  checkShizuku();
 }
 protected void onResume(){super.onResume();checkShizuku();poll();}
 protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
 @Override public void onBackPressed(){
  if(picker.getVisibility()==View.VISIBLE)showMain();else super.onBackPressed();
 }
 protected void onDestroy(){
  // Deliberately does not stop or unbind: the session must survive this screen going to the background.
  Shizuku.removeRequestPermissionResultListener(listener);
  handler.removeCallbacks(tick);
  super.onDestroy();
 }
}
