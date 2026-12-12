package local.pad.penprobe;

// Operates on complete SYN_REPORT frames. No Android dependencies.
final class Filter {
 interface Output {void emit(int action,float x,float y)throws Exception;}
 // Debug hook: observes decisions only, never changes them. May be null.
 interface Trace {void mark(long now,String kind,int slot,int a,int b);}
 static final class Slot {
  int x=-1,y=-1,m,large; boolean live,palm,dirty;
 }
 final Slot[] slots=new Slot[10];
 final Output out;
 Trace trace;
 final int mode,w,h;
 final boolean limited,bridge;
 // Tunables. Defaults are the shipped v0.4 behaviour; replay may override them.
 int bridgeMs=48,joinPx=56,largeMajor=10,largeFrames=3;
 boolean edgeLimit=true; // 12–88% x, 16–84% y area limit; trial only
 int active=-1,starts,ends,blocks,joined,edges,strokes,moves,cut,maxLive,rawSmall;
 int zoneW,zoneH,zoneHits,secondary;
 long now;
 boolean inZone(float a,float b){
  return limited&&zoneW>0&&zoneH>0&&a>=w*(100-zoneW)/100f&&b>=h*(100-zoneH)/100f;
 }
 int cur;float x,y;long lost=-1;
 Filter(int mode,int w,int h,boolean limited,boolean bridge,Output out){
  this.mode=mode;this.w=w;this.h=h;this.limited=limited;this.bridge=bridge;this.out=out;
  for(int i=0;i<10;i++)slots[i]=new Slot();
 }
 void mark(String kind,int slot,int a,int b){if(trace!=null)trace.mark(now,kind,slot,a,b);}
 void close()throws Exception{
  if(active!=-1){mark("up",active,Math.round(x),Math.round(y));active=-1;lost=-1;out.emit(1,x,y);}
 }
 void expire(long now)throws Exception{
  this.now=now;
  if(lost>=0&&now-lost>=bridgeMs){mark("expire",active,0,0);close();}
 }
 void drop(long now)throws Exception{
  if(bridge){lost=now;active=-2;mark("bridge",-1,0,0);}else close();
 }
 void abs(int code,int val,long now)throws Exception{
  this.now=now;
  if(code==47){cur=val;return;}
  if(cur<0||cur>=10)return;
  Slot s=slots[cur];
  if(code==57){
   if(cur==active){ends++;drop(now);}
   s.live=val>=0;s.large=0;s.palm=false;
   if(s.live){starts++;s.m=0;}
  }else if(code==48)s.m=val;
  else if(code==53)s.x=val;
  else if(code==54)s.y=val;
  else return;
  s.dirty=true;
 }
 void frame(long now)throws Exception{
  expire(now);
  int best=-1,n=0;float bx=0,by=0,score=Float.MAX_VALUE;
  for(int i=0;i<10;i++){
   Slot s=slots[i];boolean change=s.dirty;s.dirty=false;
   if(!s.live)continue;
   n++;
   if(s.palm||!change)continue;
   if(s.m>=largeMajor){
    // Suppress the first enlarged sample, but don't cancel an entire stroke on a spike.
    if(active==i&&++s.large<largeFrames)continue;
    s.palm=true;blocks++;mark("block",i,s.m,0);
    if(active==i){cut++;mark("cut",i,s.m,0);close();}
    continue;
   }
   s.large=0;
   if(s.m<=0||s.x<0||s.y<0)continue;
   rawSmall++;

   float[] p=MapXY.map(s.x,s.y,mode,w,h);
   if(i!=active){
    boolean resume=lost>=0 && inZone(x,y) && (p[0]-x)*(p[0]-x)+(p[1]-y)*(p[1]-y)<=joinPx*joinPx;
    if(inZone(p[0],p[1])&&!resume){s.palm=true;zoneHits++;mark("zone",i,Math.round(p[0]),Math.round(p[1]));continue;}
    if(active>=0&&limited){s.palm=true;secondary++;mark("second",i,s.m,0);continue;}
    if(active>=0)continue;
   }
   if(limited&&edgeLimit&&(p[0]<w*.12f||p[0]>w*.88f||p[1]<h*.16f||p[1]>h*.84f)){
    if(active==i){edges++;mark("edge",i,Math.round(p[0]),Math.round(p[1]));close();}continue;
   }
   float d=(x-p[0])*(x-p[0])+(y-p[1])*(y-p[1]);
   float rank=lost>=0?d:s.m;
   if(rank<score){score=rank;best=i;bx=p[0];by=p[1];}
  }
  maxLive=Math.max(maxLive,n);
  if(best<0)return;
  if(lost>=0){
   if(score<=joinPx*joinPx){active=best;lost=-1;joined++;mark("join",best,Math.round(bx),Math.round(by));}
   else{mark("unjoin",best,Math.round(bx),Math.round(by));close();}
  }
  if(active>=0&&x==bx&&y==by)return;
  x=bx;y=by;curSize=slots[best].m;
  if(active<0){out.emit(0,x,y);active=best;strokes++;mark("start",best,curSize,0);}
  else{out.emit(2,x,y);moves++;}
 }
 int curSize;
 String report(){
  return "右下拦截 "+zoneHits+"   伴随触点 "+secondary+"   落笔 "+strokes+"   移动 "+moves+"   短断续接 "+joined+"   超出区域 "+edges+
   "\n触点 "+starts+"   同时最多 "+maxLive+"   小触点更新 "+rawSmall+"   笔触 ID 结束 "+ends+
   "\n过滤大触点 "+blocks+"   笔触转大 "+cut;
 }
}
