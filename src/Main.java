package local.pad.penprobe;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

public class Main extends Activity {
 IBinder service;TextView status;Board board;int mode=6;boolean compat;CheckBox bridge;String report="";boolean running,external,visible;Handler handler=new Handler(Looper.getMainLooper());
 Shizuku.UserServiceArgs args;
 String[] labels={"原向","左右翻转","上下翻转","旋转 180°","交换 XY","交换后反转 X","交换后反转 Y","交换后反转 XY"};
 int zw,zh;TextView note;
 void updateNote(){
  note.setText((zw*zh==0?"右下防误触已关":"右下防误触   宽 "+zw+"%   高 "+zh+"%")+"     ·     阴影内不能起笔，可从外面划入。点顶栏看统计。");
  board.invalidate();
 }
 void zone(){
  if(running){Toast.makeText(this,"先停止预览或试画",Toast.LENGTH_SHORT).show();return;}
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(24),dp(8),dp(24),0);
  TextView caption=new TextView(this);box.addView(caption);
  SeekBar width=new SeekBar(this),height=new SeekBar(this);
  width.setMax(60);height.setMax(75);width.setProgress(zw);height.setProgress(zh);
  box.addView(width,-1,dp(46));box.addView(height,-1,dp(46));
  Runnable refresh=()->caption.setText("上方调宽度 "+width.getProgress()+"%     下方调高度 "+height.getProgress()+"%\n从屏幕右下角算起，任一项调到 0 即关闭。");
  SeekBar.OnSeekBarChangeListener l=new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar b,int v,boolean u){refresh.run();}
   public void onStartTrackingTouch(SeekBar b){}
   public void onStopTrackingTouch(SeekBar b){}
  };
  width.setOnSeekBarChangeListener(l);height.setOnSeekBarChangeListener(l);refresh.run();
  new AlertDialog.Builder(this).setTitle("右下防误触区").setView(box).setPositiveButton("保存",(d,i)->{
    zw=width.getProgress();zh=height.getProgress();getPreferences(0).edit().putInt("zw",zw).putInt("zh",zh).apply();updateNote();
  }).setNegativeButton("取消",null).show();
 }
 int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
 class Board extends View{
  int[] trace=new int[0]; Paint paint=new Paint(1); float tx=-1,ty=-1;int x=-1,y=-1,m;
  Board(){super(Main.this);setBackgroundColor(0xffeaf1f7);}
  public boolean onTouchEvent(MotionEvent e){tx=e.getX();ty=e.getY();invalidate();return true;}
  protected void onDraw(Canvas c){
   int[] a=new int[2];getLocationOnScreen(a);
   paint.setStyle(Paint.Style.FILL);paint.setColor(0xff2166bc);paint.setTextSize(dp(15));
   if(trace.length>0){
    c.drawText("本次转换轨迹   ·   橙点标记每次落笔，蓝线表示拟发送路径",dp(18),dp(27),paint);
    float k=Math.min((getWidth()-dp(20))/3200f,(getHeight()-dp(44))/2136f),left=(getWidth()-3200*k)/2;
    paint.setColor(0x33d06421);
    c.drawRect(left+3200*k*(100-zw)/100,dp(34)+2136*k*(100-zh)/100,left+3200*k,dp(34)+2136*k,paint);
    float u=0,v=0;paint.setStrokeWidth(dp(2));
    for(int val:trace){
     float h=left+((val>>14)&16383)*k,j=dp(34)+(val&16383)*k;
     if((val>>28)!=0){paint.setColor(0xffdd560d);c.drawCircle(h,j,dp(4),paint);}
     else{paint.setColor(0xff2166bc);c.drawLine(u,v,h,j,paint);}
     u=h;v=j;
    }
    return;
   }
   paint.setColor(0x33d06421);c.drawRect(32*(100-zw)-a[0],21.36f*(100-zh)-a[1],getWidth(),getHeight(),paint);
   paint.setColor(0xff2166bc);
   c.drawText("蓝点为实际触摸     橙圈为转换结果     "+(x<0?"":"X "+x+"   Y "+y+"   接触长轴 "+m),dp(18),dp(30),paint);
   if(tx>=0)c.drawCircle(tx,ty,dp(5),paint);
   if(x>=0){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(0xffdd560d);c.drawCircle(x-a[0],y-a[1],dp(11),paint);}
  }
 }
 void say(String s){report=s;status.setText(labels[mode]+"  |  "+s);}
 void details(){
  TextView t=new TextView(this);t.setPadding(32,24,32,24);t.setTextIsSelectable(true);t.setText(labels[mode]+"\n"+report);
  ScrollView sv=new ScrollView(this);sv.addView(t);
  new AlertDialog.Builder(this).setTitle("测试详情").setView(sv).setPositiveButton("关闭",null).show();
 }
 void button(LinearLayout bar,String title,Runnable click){
  Button b=new Button(this);b.setText(title);b.setTextSize(14);b.setOnClickListener(v->{try{click.run();}catch(Throwable e){say(Pen.msg(e));}});
  bar.addView(b,new LinearLayout.LayoutParams(0,-2,1));
 }
 ServiceConnection connection=new ServiceConnection(){
  public void onServiceConnected(ComponentName c,IBinder b){service=b;say("Shizuku 已连接，点击预览后在下方轻点");}
  public void onServiceDisconnected(ComponentName c){service=null;running=false;say("服务断开，请重新连接");}
 };
 void connect(){
  if(!Shizuku.pingBinder()){say("请先启动 Shizuku，然后重新打开本应用");return;}
  if(Shizuku.checkSelfPermission()!=0){Shizuku.requestPermission(17);return;}
  if(service!=null&&service.isBinderAlive()){say("服务已连接");return;}
  say("正在连接…");Shizuku.bindUserService(args,connection);
 }
 Shizuku.OnRequestPermissionResultListener listener=(req,res)->{if(res==0)connect();else say("未授权");};
 void call(int code,int uid){
  if(service==null){say("请先连接 Shizuku");return;}
  Parcel p=Parcel.obtain(),r=Parcel.obtain();
  try{
   if(code==1){
    Rect size=getWindowManager().getCurrentWindowMetrics().getBounds();
    if(size.width()!=3200||size.height()!=2136){say("请横屏全屏使用，当前窗口 "+size.width()+" × "+size.height());return;}
    p.writeInt(mode);p.writeInt(size.width());p.writeInt(size.height());p.writeInt(uid);p.writeInt(compat?1:0);p.writeInt(bridge.isChecked()?1:0);p.writeInt(zw);p.writeInt(zh);p.writeString("net.huanci.hsjpro");p.writeInt(1);p.writeInt(-1);external=uid>0;
   }
   service.transact(code,p,r,0);r.readException();say(r.readString());
   board.x=r.readInt();board.y=r.readInt();board.m=r.readInt();running=r.readInt()!=0;board.trace=new int[r.readInt()];for(int j=0;j<board.trace.length;j++)board.trace[j]=r.readInt();board.invalidate();
   if(running&&visible){handler.removeCallbacks(tick);handler.postDelayed(tick,12);}
  }catch(Throwable e){say(Pen.msg(e));running=false;}finally{p.recycle();r.recycle();}
 }
 Runnable tick=()->call(3,0);
 void start(boolean send){
  if(running){say("请先停止当前测试");return;}
  if(!send){call(1,0);return;}
  try{
   int uid=getPackageManager().getApplicationInfo("net.huanci.hsjpro",0).uid;
   new AlertDialog.Builder(this).setTitle(compat?"兼容试画 · 只打开空白画布":"定向试画 · 只打开空白画布")
    .setMessage((compat?"兼容模式检查前台应用，未锁定窗口 UID。请勿分屏、打开浮窗或操作通知，以免误触。\n":"")+"启动后请在 60 秒内切回已开启笔模式的空白画布，切回后稍等 2 秒再落笔。仅在屏幕中间约 70% 区域动笔。小触点包括手指都会模拟成笔。退出画世界 Pro 或 5 分钟后停止。")
    .setPositiveButton("开始",(d,i)->call(1,uid)).setNegativeButton("取消",null).show();
  }catch(Exception e){say("未找到画世界 Pro（net.huanci.hsjpro）");}
 }
 void capture(){
  if(!running){say("先开启预览或试画，再采样");return;}
  new AlertDialog.Builder(this).setTitle("原始触点采样（调试）")
   .setMessage("仅记录当前运行中的触点时间、坐标和接触长轴，最多 60 秒，写入平板 /data/local/tmp/penprobe-debug/。不记录屏幕内容、截图或输入文字。采样中顶栏显示「采样中」，停止或离开即结束。")
   .setPositiveButton("开始采样",(d,i)->call(4,0)).setNegativeButton("取消",null).show();
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);zw=getPreferences(0).getInt("zw",34);zh=getPreferences(0).getInt("zh",48);mode=getPreferences(0).getInt("mode",6);
  args=new Shizuku.UserServiceArgs(new ComponentName(this,Pen.class)).daemon(false).processNameSuffix("pen").version(6);
  Shizuku.addRequestPermissionResultListener(listener);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(38),dp(18),dp(34));root.setBackgroundColor(Color.WHITE);
  status=new TextView(this);status.setTextSize(15);status.setTextColor(0xff143957);status.setMaxLines(3);status.setOnClickListener(v->details());root.addView(status);
  say("先连接 Shizuku，再开启只读预览");
  note=new TextView(this);note.setText("回到此页看转换轨迹，点顶栏查看完整统计。续接可能连上相邻短笔，写小字时可关闭。");note.setTextSize(14);root.addView(note);
  LinearLayout bar=new LinearLayout(this);root.addView(bar);
  button(bar,"1  连接",this::connect);button(bar,"2  预览",()->start(false));
  button(bar,"切换方向",()->{if(running){call(2,0);} mode=(mode+1)%8;getPreferences(0).edit().putInt("mode",mode).apply();say("方向已保存，请重新预览");});
  button(bar,"防误触",this::zone);button(bar,"采样",this::capture);button(bar,"停止",()->call(2,0));button(bar,"定向（实验）",()->{compat=false;start(true);});button(bar,"兼容",()->{compat=true;start(true);});
  bridge=new CheckBox(this);bridge.setText("短断续接 48 ms");bridge.setChecked(true);bar.addView(bridge);
  board=new Board();root.addView(board,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);updateNote();
 }
 protected void onResume(){super.onResume();visible=true;if(service!=null)call(3,0);}
 protected void onPause(){visible=false;handler.removeCallbacks(tick);if(running&&!external)call(2,0);super.onPause();}
 protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(listener);if(service!=null)try{call(2,0);Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}super.onDestroy();}
}
