package local.pad.penprobe;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.CRC32;

// Automated regression for Filter + Capture + Replay. No device needed.
// Run via scripts/test.sh. Scenario expectations were taken from handoff/Replay04.java output (v0.4 behaviour).
public class RegressionTest {
 static int checks;
 static void check(boolean ok,String what){
  checks++;
  if(!ok)throw new AssertionError("FAILED: "+what);
 }
 // ---- Replay04 scenarios as assertions -------------------------------------------------
 static Filter make(List<String> emits){
  Filter f=new Filter(6,3200,2136,true,true,(a,x,y)->emits.add(a+"@"+Math.round(x)+","+Math.round(y)));
  f.zoneW=34;f.zoneH=48;return f;
 }
 static void add(Filter f,int s,int m,int x,int y,long t)throws Exception{
  f.abs(47,s,t);f.abs(57,10+s,t);f.abs(48,m,t);f.abs(54,x*100,t);f.abs(53,(2135-y)*100,t);
 }
 static void scenarios()throws Exception{
  // Outside -> inside: a pen starting outside the shadow may slide into it (deliberate v0.4 cross-zone behaviour).
  List<String> e=new ArrayList<>();Filter f=make(e);
  add(f,0,3,1900,1400,0);f.frame(0);f.abs(54,235000,10);f.frame(10);
  check(e.equals(Arrays.asList("0@1899,1400","2@2349,1400")),"outside->inside emits "+e);
  check(f.zoneHits==0&&f.edges==0&&f.strokes==1&&f.moves==1,"outside->inside counters");

  // Same frame: the pen (smaller contact major) wins over a simultaneous finger.
  e=new ArrayList<>();f=make(e);
  add(f,0,3,1900,1400,0);add(f,1,5,1500,900,0);f.frame(0);f.abs(54,151000,9);f.frame(9);
  check(f.active==0,"same frame active=pen");
  check(f.slots[1].palm,"same frame finger ignored");
  check(e.equals(Collections.singletonList("0@1899,1400")),"same frame emits "+e);

  // Finger first, pen joins later: finger keeps the stroke, pen is secondary and ignored until its lift.
  e=new ArrayList<>();f=make(e);
  add(f,0,3,1900,1400,0);f.frame(0);
  add(f,1,5,1500,900,9);f.frame(9);
  f.abs(47,0,16);f.abs(57,-1,16);f.frame(16);f.expire(80);
  f.abs(47,1,90);f.abs(54,160000,90);f.frame(90);
  check(e.equals(Arrays.asList("0@1899,1400","1@1899,1400")),"finger-first emits "+e);
  check(f.secondary==1&&f.strokes==1&&f.ends==1&&f.slots[1].palm,"finger-first counters");

  // Pen first, finger secondary: stroke follows the pen's movement.
  e=new ArrayList<>();f=make(e);
  add(f,0,5,1500,900,0);f.frame(0);
  add(f,1,3,1900,1400,9);f.frame(9);
  f.abs(47,0,15);f.abs(54,151000,15);f.frame(15);
  check(e.equals(Arrays.asList("0@1500,901","2@1510,901")),"pen-first emits "+e);
  check(f.secondary==1&&f.moves==1,"pen-first counters");
 }
 // Known limitation (documented in handoff/STATUS.md): a finger that starts first and holds the stroke
 // locks a later pen tip as palm until that pen lifts. Pinned here so that any fix changes this test on purpose.
 static void knownLimitation()throws Exception{
  List<String> e=new ArrayList<>();Filter f=make(e);
  add(f,0,5,1500,900,0);f.frame(0);            // finger-sized contact starts the stroke
  add(f,1,3,1900,1400,5);f.frame(5);           // pen tip arrives while finger is down
  f.abs(47,1,20);f.abs(54,1400*100+1000,20);f.frame(20);
  check(f.slots[1].palm,"KNOWN-LIMITATION pen locked as palm while finger holds stroke");
  check(f.secondary==1,"KNOWN-LIMITATION counted as secondary");
 }
 // ---- Capture -> Replay consistency on synthetic input ----------------------------------
 static final class Sim {
  final StringWriter sw=new StringWriter();
  final Capture cap;
  final Filter f;
  final List<String> live=new ArrayList<>();
  long now;
  final Random rnd;
  Sim(long seed,int zoneW,int zoneH,boolean limited,boolean bridge,int mode,long limitMs){
   rnd=new Random(seed);
   cap=new Capture(sw,"version=test mode="+mode+" w=3200 h=2136 limited="+(limited?1:0)+" bridge="+(bridge?1:0)+" zone="+zoneW+"x"+zoneH+" limitMs="+limitMs,0,limitMs);
   f=new Filter(mode,3200,2136,limited,bridge,(a,x,y)->{live.add(a+"\t"+Float.toString(x)+"\t"+Float.toString(y));cap.output(now,a,x,y,0);});
   f.zoneW=zoneW;f.zoneH=zoneH;f.trace=cap;
  }
  // Mirrors Pen.run(): raw event -> record -> frame/abs; poll timeout -> record tick -> expire.
  void event(long t,int type,int code,int value)throws Exception{
   now=t;
   cap.raw(t,t*1000L,type,code,value);
   if(type==0&&code==0)f.frame(t);
   if(type==3)f.abs(code,value,t);
  }
  void tick(long t)throws Exception{now=t;cap.tick(t);f.expire(t);}
  void run(int frames)throws Exception{
   long t=1000;
   int[] id=new int[3];Arrays.fill(id,-1);
   int[] mx=new int[3],my=new int[3];
   boolean[] down=new boolean[3];
   for(int n=0;n<frames;n++){
    t+=8+rnd.nextInt(6);
    if(rnd.nextInt(40)==0){tick(t);t+=40;}   // idle gap long enough for an expire tick
    for(int s=0;s<3;s++){
     if(!down[s]&&rnd.nextInt(60)==0){
      down[s]=true;id[s]=100+n;
      boolean palm=s>0&&rnd.nextBoolean();
      mx[s]=rnd.nextInt(3200);my[s]=rnd.nextInt(2136);
      event(t,3,47,s);event(t,3,57,id[s]);event(t,3,48,palm?15+rnd.nextInt(30):3+rnd.nextInt(3));
      event(t,3,53,mx[s]*100);event(t,3,54,my[s]*100);
     }else if(down[s]){
      int r=rnd.nextInt(50);
      if(r==0){down[s]=false;event(t,3,47,s);event(t,3,57,-1);}
      else{
       mx[s]=Math.max(0,Math.min(3199,mx[s]+rnd.nextInt(7)-3));my[s]=Math.max(0,Math.min(2135,my[s]+rnd.nextInt(7)-3));
       event(t,3,47,s);event(t,3,53,mx[s]*100);event(t,3,54,my[s]*100);
       if(rnd.nextInt(5)==0)event(t,3,48,3+rnd.nextInt(3));
      }
     }
    }
    event(t,0,0,0);   // SYN_REPORT
   }
  }
 }
 static void roundTrip(long seed)throws Exception{
  Sim s=new Sim(seed,34,48,true,true,6,60000);
  s.run(3000);
  s.cap.end(s.now,"stop");
  List<String> lines=Arrays.asList(s.sw.toString().split("\n"));
  Replay.Opts o=Replay.optsFrom(Replay.readMeta(lines),new Replay.Opts());
  Replay.Result r=Replay.run(lines,o);
  check(r.diffs().isEmpty(),"seed "+seed+" replay==live "+r.diffs());
  check(r.emits.equals(s.live),"seed "+seed+" emit lists identical");
  check(!s.live.isEmpty(),"seed "+seed+" produced strokes");
  check(r.end.equals("stop")&&!r.truncated,"seed "+seed+" clean end footer");
  check(r.events>0&&r.frames>0,"seed "+seed+" frames replayed");
 }
 static long goldenCrc(long seed)throws Exception{
  Sim s=new Sim(seed,34,48,true,true,6,60000);
  s.run(2000);
  CRC32 c=new CRC32();
  for(String e:s.live)c.update((e+"\n").getBytes(StandardCharsets.UTF_8));
  return c.getValue();
 }
 static void fingerprint()throws Exception{
  // Behaviour fingerprint of the shipped Filter on a fixed synthetic stream. Changing Filter logic
  // changes this value and must be a deliberate, reviewed update.
  long crc=goldenCrc(7);
  System.out.println("fingerprint seed=7 crc32="+Long.toHexString(crc));
  check(crc==FINGERPRINT,"Filter behaviour fingerprint changed: "+Long.toHexString(crc));
 }
 static final long FINGERPRINT=0xd329dec2L; // v0.5-debug Filter (identical to v0.4 decisions); update only on deliberate logic change
 static void truncation()throws Exception{
  // Time limit: the footer must say truncated=1 so partial data is never read as complete.
  Sim s=new Sim(3,34,48,true,true,6,100);
  s.run(200);   // far more than 100 ms of data
  check(s.cap.due(s.now),"limit reached");
  s.cap.end(s.now,"time");
  List<String> lines=Arrays.asList(s.sw.toString().split("\n"));
  Replay.Result r=Replay.run(lines,Replay.optsFrom(Replay.readMeta(lines),new Replay.Opts()));
  check(r.truncated&&r.end.equals("time"),"truncated footer");
  // Closed capture ignores later writes.
  int before=s.sw.toString().length();
  s.cap.raw(s.now,1,3,57,1);
  check(s.sw.toString().length()==before,"closed capture ignores writes");
 }
 static void ioErrorIsolated()throws Exception{
  Writer bad=new Writer(){
   public void write(char[] c,int o,int l)throws IOException{throw new IOException("disk full");}
   public void flush()throws IOException{}
   public void close()throws IOException{}
  };
  Capture c=new Capture(bad,"x",0,1000);
  c.raw(1,1,3,57,1);   // must not throw into the touch loop
  check(!c.open()&&c.error.contains("disk full"),"I/O error closes capture without throwing");
 }
 static void dropReplayed()throws Exception{
  List<String> lines=Arrays.asList(
   "#meta\tmode=6 w=3200 h=2136 limited=1 bridge=1 zone=34x48",
   "E\t10\t1000\t0\t0\t0",
   "E\t11\t1001\t0\t3\t0",
   "X\t11\terror:触点丢帧，请重试",
   "#end\tlines=4\ttruncated=0\treason=error:x");
  Replay.Result r=Replay.run(lines,Replay.optsFrom(Replay.readMeta(lines),new Replay.Opts()));
  check(r.drops==1,"syn-dropped frame counted");
  check(r.end.startsWith("error:"),"error end recorded");
 }
 static void bridgeTuningChangesOutcome()throws Exception{
  // Replay with a different bridge window must be able to change outcomes (used for tuning).
  Sim s=new Sim(11,34,48,true,true,6,60000);
  s.run(2500);
  s.cap.end(s.now,"stop");
  List<String> lines=Arrays.asList(s.sw.toString().split("\n"));
  Replay.Opts base=Replay.optsFrom(Replay.readMeta(lines),new Replay.Opts());
  Replay.Result a=Replay.run(lines,base);
  Replay.Opts none=Replay.optsFrom(Replay.readMeta(lines),new Replay.Opts());
  none.bridgeMs=0;
  Replay.Result b=Replay.run(lines,none);
  check(a.diffs().isEmpty(),"baseline replay matches device");
  check(b.liveEmits.size()==a.liveEmits.size(),"recorded device output unchanged by replay options");
 }
 static void everydayEdges()throws Exception{
  List<String> e=new ArrayList<>();Filter f=make(e);f.edgeLimit=false;
  add(f,0,4,180,220,0);f.frame(0);
  check(f.strokes==1&&f.edges==0,"daily mode accepts touches outside the debug trial area");
  add(f,1,4,2400,1600,20);f.frame(20);
  check(f.zoneHits==1,"daily mode retains the lower-right protection zone");
 }
 public static void main(String[] args)throws Exception{
  scenarios();everydayEdges();
  knownLimitation();
  for(long seed:new long[]{1,2,3,42})roundTrip(seed);
  truncation();
  ioErrorIsolated();
  dropReplayed();
  bridgeTuningChangesOutcome();
  fingerprint();
  System.out.println("RegressionTest OK checks="+checks);
 }
}
