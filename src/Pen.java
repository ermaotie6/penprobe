package local.pad.penprobe;

import android.os.*;
import android.system.*;
import android.view.*;
import android.content.ComponentName;
import java.io.*;
import java.nio.*;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.util.Log;

public class Pen extends Binder {
 volatile boolean stop,running;
 volatile String status="已连接";
 volatile int px=-1,py=-1,size;
 int w,h,mode,target;
 static final class FocusExit extends Exception {}
 int zoneW,zoneH;boolean bridge; int failures,used; Filter filter;
 final int[] trace=new int[8192];
 // Debug capture (opt-in, time-limited, written under CAPTURE_DIR by this process).
 static final String CAPTURE_DIR="/data/local/tmp/penprobe-debug";
 volatile boolean wantCapture; boolean capDone; Capture cap; String capPath="",devNode="",why="";
 long curNow;
 String allow="net.huanci.hsjpro";boolean edgeLimit=true;
 // Only the two calibrated orientations; -1 keeps the legacy debug behaviour.
 int rotation=-1;
 Object windowManager;
 Method displayRotation;
 boolean allowed(String pkg){return pkg.equals(allow);}
 boolean correctRotation()throws Exception{
  return rotation<0||((Integer)displayRotation.invoke(windowManager))==rotation;
 }
 static final class RotationExit extends Exception {}
 void forward(int a,float sx,float sy)throws Exception{
  x=sx;y=sy;px=Math.round(x);py=Math.round(y);size=filter.curSize;
  if(target>0&&a!=1&&used<trace.length)trace[used++]=(a==0?1<<28:0)|(px<<14)|py;
  int res=target==0?1:0;
  try{send(a);}
  catch(FocusExit e){res=3;throw e;}
  catch(Exception e){failures++;res=2;throw e;}
  finally{if(cap!=null)cap.output(curNow,a,x,y,res);}
 }
 long down;
 float x,y;
 Object input,atm;
 Method inject,focus;
 boolean compat;
 int penDevice;
 String stage="";
 String track(){return compat?"兼容":"定向";}
 static String msg(Throwable e){
  StringBuilder s=new StringBuilder();
  for(int n=0;e!=null&&n<8;n++,e=e.getCause()){
   if(e instanceof java.lang.reflect.InvocationTargetException && e.getCause()!=null)continue;
   if(s.length()>0)s.append("\n");
   s.append(e.toString());
  }
  return s.toString();
 }
 public synchronized boolean onTransact(int code,Parcel p,Parcel r,int flags)throws RemoteException{
  if(code==16777114){stop=true;System.exit(0);}
  if(code<1||code>4)return super.onTransact(code,p,r,flags);
  if(code==1&&!running){
   mode=p.readInt(); w=p.readInt();h=p.readInt(); target=p.readInt();compat=p.readInt()!=0;stage="初始化";penDevice=0;
   px=py=-1; filter=null;used=failures=0;bridge=p.readInt()!=0;zoneW=p.readInt();zoneH=p.readInt();allow=p.readString();edgeLimit=p.readInt()!=0;rotation=p.readInt();stop=false;running=true;status="正在检查触屏";
   capDone=false;wantCapture=false;cap=null;capPath="";
   new Thread(this::run).start();
  }
  if(code==2)stop=true;
  if(code==4){
   if(!running)status="未在运行，无法采样";
   else if(!edgeLimit)status="日常笔模式不采样";
   else if(capDone)status="本次运行已采样过，请重新预览或试画";
   else{wantCapture=true;status="已请求采样，下一帧开始记录";}
  }
  r.writeNoException();r.writeString(status);r.writeInt(px);r.writeInt(py);r.writeInt(size);boolean busy=running;r.writeInt(busy?1:0);
  int len=!busy&&target>0?used:0;
  r.writeInt(len);for(int j=0;j<len;j++)r.writeInt(trace[j]);return true;
 }
 void setup()throws Exception{
  IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"input");
  String name="android.hardware.input.IInputManager";
  input=Class.forName(name+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
  Class<?> api=Class.forName(name);
  inject=compat?api.getMethod("injectInputEvent",InputEvent.class,int.class):api.getMethod("injectInputEventToTarget",InputEvent.class,int.class,int.class);
  try{
   for(int id:(int[])api.getMethod("getInputDeviceIds").invoke(input)){
    InputDevice d=(InputDevice)api.getMethod("getInputDevice",int.class).invoke(input,id);
    if(d!=null&&d.supportsSource(InputDevice.SOURCE_STYLUS)){penDevice=id;break;}
   }
  }catch(ReflectiveOperationException ignored){}
  atm=Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
  focus=Class.forName("android.app.IActivityTaskManager").getMethod("getFocusedRootTaskInfo");
  if(rotation>=0){
   IBinder window=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"window");
   windowManager=Class.forName("android.view.IWindowManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,window);
   displayRotation=Class.forName("android.view.IWindowManager").getMethod("getDefaultDisplayRotation");
  }
 }
 boolean foreground()throws Exception{
  Object info=focus.invoke(atm);
  if(info==null)return false;
  ComponentName top=(ComponentName)info.getClass().getField("topActivity").get(info);
  return top!=null&&allowed(top.getPackageName());
 }
 void send(int action)throws Exception{
  if(target==0)return;
  stage=track()+" · "+(action==0?"落笔":action==1?"抬笔":action==2?"移动":"取消")+" · 设备 "+penDevice;
  if(compat && !foreground())throw new FocusExit();
  if(!correctRotation())throw new RotationExit();
  long t=SystemClock.uptimeMillis();
  if(action==0)down=t;
  MotionEvent.PointerProperties pp=new MotionEvent.PointerProperties();pp.id=0;pp.toolType=MotionEvent.TOOL_TYPE_STYLUS;
  MotionEvent.PointerCoords pc=new MotionEvent.PointerCoords();pc.x=x;pc.y=y;pc.pressure=action==0||action==2?0.65f:0f;pc.size=.02f;
  MotionEvent e=MotionEvent.obtain(down,t,action,1,new MotionEvent.PointerProperties[]{pp},new MotionEvent.PointerCoords[]{pc},0,0,1,1,penDevice,0,InputDevice.SOURCE_STYLUS,0);
  try{
   // Hidden API: reflective so the public SDK android.jar compiles. Display 0 is the default anyway.
   try{MotionEvent.class.getMethod("setDisplayId",int.class).invoke(e,0);}catch(ReflectiveOperationException ignored){}
   int sync=action==2?0:1;
   boolean ok=compat?(Boolean)inject.invoke(input,e,sync):(Boolean)inject.invoke(input,e,sync,target);
   if(!ok)throw new IOException("系统未接受笔事件");
  }finally{e.recycle();}
 }
 String node()throws Exception{
  java.lang.Process cmd=new ProcessBuilder("/system/bin/getevent","-lp").redirectErrorStream(true).start();
  String path=null,found=null;
  try(BufferedReader br=new BufferedReader(new InputStreamReader(cmd.getInputStream()))){
   String line;while((line=br.readLine())!=null){
    if(line.startsWith("add device"))path=line.substring(line.lastIndexOf(' ')+1);
    if(line.contains("\"NVTCapacitiveTouchScreen\""))found=path;
   }
  }finally{cmd.destroy();}
  if(found==null||!found.matches("/dev/input/event[0-9]+"))throw new IOException("未找到 NVTCapacitiveTouchScreen");
  return found;
 }
 long limitMs(){return target==0?60000:120000;}
 void openCapture(){
  try{
   File dir=new File(CAPTURE_DIR);dir.mkdirs();
   String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date());
   File f=new File(dir,"capture-"+stamp+"-"+(target==0?"preview":"trial")+".tsv");
   Writer wr=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f),"UTF-8"));
   String meta="version=0.5-debug mode="+mode+" w="+w+" h="+h+" limited="+(target>0?1:0)+" bridge="+((bridge&&target>0)?1:0)
    +" zone="+zoneW+"x"+zoneH+" allow="+allow+" edge="+(edgeLimit?1:0)+" compat="+(compat?1:0)+" dev="+devNode+" stylus="+penDevice+" wall="+stamp+" limitMs="+limitMs();
   cap=new Capture(wr,meta,SystemClock.uptimeMillis(),limitMs());
   filter.trace=cap;capPath=f.getAbsolutePath();capDone=true;
   status=(target==0?"预览":"试画")+" · 采样中（最多 "+(limitMs()/1000)+" 秒）";
  }catch(Exception e){status="采样无法开始 · "+msg(e);}
 }
 // Non-drawing probe for targeted injection: one stylus HOVER_MOVE (no pressure) to the target.
 // Records whether the system accepts it, so a failing 定向 path is visible before any stroke.
 String probeResult="未探测";
 void probe(){
  // Probe the centre and the four corners of the trial area, one hover each. Hover never draws.
  float[][] pts={{.5f,.5f},{.12f,.16f},{.88f,.16f},{.12f,.84f},{.88f,.84f}};
  String[] names={"中心","左上","右上","左下","右下"};
  StringBuilder sb=new StringBuilder("探测：");
  for(int k=0;k<pts.length;k++){
   String r;
   try{
    long t=SystemClock.uptimeMillis();
    MotionEvent.PointerProperties pp=new MotionEvent.PointerProperties();pp.id=0;pp.toolType=MotionEvent.TOOL_TYPE_STYLUS;
    MotionEvent.PointerCoords pc=new MotionEvent.PointerCoords();pc.x=w*pts[k][0];pc.y=h*pts[k][1];pc.pressure=0f;pc.size=.02f;
    MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_HOVER_MOVE,1,new MotionEvent.PointerProperties[]{pp},new MotionEvent.PointerCoords[]{pc},0,0,1,1,penDevice,0,InputDevice.SOURCE_STYLUS,0);
    try{
     try{MotionEvent.class.getMethod("setDisplayId",int.class).invoke(e,0);}catch(ReflectiveOperationException ignored){}
     boolean ok=compat?(Boolean)inject.invoke(input,e,0):(Boolean)inject.invoke(input,e,0,target);
     r=ok?"通过":"返回false";
    }finally{e.recycle();}
   }catch(Throwable th){
    Throwable c=th instanceof java.lang.reflect.InvocationTargetException&&th.getCause()!=null?th.getCause():th;
    r=c instanceof IllegalArgumentException?"拒绝(非目标窗口)":"异常("+c.getClass().getSimpleName()+")";
   }
   sb.append(names[k]).append(' ').append(r).append(k<pts.length-1?"；":"");
  }
  probeResult=sb.toString();
  status=probeResult;
 }
 void endCapture(String reason){
  if(cap==null)return;
  cap.end(SystemClock.uptimeMillis(),reason);
  if(!cap.error.isEmpty())status+=" · 采样写入错误 "+cap.error;
  if(filter!=null)filter.trace=null;
  cap=null;
 }
 void run(){
  FileDescriptor fd=null;
  try{
   filter=new Filter(mode,w,h,target>0,bridge&&target>0,this::forward);filter.zoneW=zoneW;filter.zoneH=zoneH;filter.edgeLimit=edgeLimit;
   String dev=node();devNode=dev;
   if(target!=0){
    if(target<10000)throw new IOException("应用 UID 无效");
    setup();status="请切换到画世界 Pro";
    long wait=SystemClock.elapsedRealtime()+60000;
    while(!stop&&!foreground()){if(SystemClock.elapsedRealtime()>wait)throw new IOException("等待画世界 Pro 超时");Thread.sleep(160);}
    if(stop){status="已停止";return;}
    Thread.sleep(2000);if(!foreground()||stop){status="已停止";return;}
    if(!correctRotation())throw new RotationExit();
    if(edgeLimit)probe();
   }
   fd=Os.open(dev,OsConstants.O_RDONLY|OsConstants.O_NONBLOCK,0);
   StructPollfd poll=new StructPollfd();poll.fd=fd;poll.events=(short)OsConstants.POLLIN;
   StructPollfd[] list={poll};byte[] data=new byte[24*64];ByteBuffer buf=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
   long until=SystemClock.elapsedRealtime()+(target==0?60000:300000),check=0;
   why="stop";
   Log.i("PenProbe","session start target="+target+" compat="+compat+" allow="+allow+" mode="+mode+" w="+w+" h="+h);
   while(!stop&&SystemClock.elapsedRealtime()<until){
    long t=SystemClock.elapsedRealtime();
    if(wantCapture&&cap==null&&!capDone){wantCapture=false;openCapture();}
    if(cap!=null&&cap.due(SystemClock.uptimeMillis())){why=cap.reason;endCapture(why);}
    if(t>=check){
     if(target!=0&&!foreground()){why="focus";break;}
     if(!correctRotation())throw new RotationExit();
     check=t+120;
     status=(target==0?"预览":"试画")+" · "+((until-t+999)/1000)+" 秒 · "+filter.strokes+" 笔"+(cap!=null?" · 采样中":"");
    }
    if(Os.poll(list,filter.lost>=0?6:60)==0){
     long now=SystemClock.uptimeMillis();curNow=now;
     if(cap!=null)cap.tick(now);
     filter.expire(now);continue;
    }
    int n=Os.read(fd,data,0,data.length);
    if(n<=0||n%24!=0)throw new IOException("需要 64 位输入事件");
    for(int i=0;i<n;i+=24){
     int type=buf.getShort(i+16),c=buf.getShort(i+18),v=buf.getInt(i+20);
     long kern=buf.getLong(i)*1000000L+buf.getLong(i+8);
     if(type==0&&c==3){
      if(cap!=null)cap.raw(SystemClock.uptimeMillis(),kern,type,c,v);
      throw new IOException("触点丢帧，请重试");
     }
     long now=SystemClock.uptimeMillis();curNow=now;
     if(cap!=null)cap.raw(now,kern,type,c,v);
     if(type==0&&c==0)filter.frame(now);
     if(type==3)filter.abs(c,v,now);
    }
   }
   if(why.equals("stop")&&!stop&&SystemClock.elapsedRealtime()>=until)why="time";
   Log.i("PenProbe","session end why="+why+" strokes="+(filter==null?0:filter.strokes)+" failures="+failures);
   status=(target==0?"预览":track())+"已结束";
  }catch(FocusExit e){why="focus";status="已离开目标应用，笔模式结束";}
  catch(RotationExit e){why="rotation";status="实际方向与所选方向不符，未继续注入。请按所选方向放置平板，或选择应用支持的方向。";Log.i("PenProbe","session end why=rotation");}
  catch(Throwable e){why="error:"+msg(e).replace("\n"," ");status=stage+" · "+msg(e);Log.e("PenProbe","session error "+msg(e).replace("\n"," "));}
  finally{
   try{if(filter!=null&&filter.active!=-1)send(3);}catch(Exception ignored){}
   try{if(fd!=null)Os.close(fd);}catch(Exception ignored){}
   if(cap!=null)endCapture(why);
   if(filter!=null)status+=" · 发送报错 "+failures+"\n"+filter.report();
   if(target!=0&&edgeLimit)status+="\n"+probeResult;
   if(!capPath.isEmpty())status+="\n采样文件 "+capPath;
   running=false;
  }
 }
}
