package local.pad.penprobe;

import java.nio.file.*;
import java.util.*;

// Offline replay of a Capture TSV through the same Filter used on the tablet.
// Drives Filter exactly like Pen.run(): E lines -> abs/frame, T lines -> expire, at recorded processing times.
// Compares the replayed emits/marks with what the device recorded (O/M lines) and reports differences.
// Usage: java -cp out local.pad.penprobe.Replay capture.tsv [--bridge-ms N] [--join-px N] [--large-major N]
//        [--large-frames N] [--zone-w N] [--zone-h N] [--bridge 0|1] [--clock proc|kernel] [--quiet]
public class Replay {
 static final class Opts {
  int mode=6,w=3200,h=2136,zoneW,zoneH,bridgeMs=48,joinPx=56,largeMajor=10,largeFrames=3;
  boolean limited=true,bridge=true,kernelClock;
 }
 static final class Result {
  final List<String> emits=new ArrayList<>(),marks=new ArrayList<>();
  final List<String> liveEmits=new ArrayList<>(),liveMarks=new ArrayList<>();
  final Map<String,String> meta=new LinkedHashMap<>();
  String end="",report="";
  boolean truncated;
  int events,frames,drops;
  List<String> diffs(){
   List<String> d=new ArrayList<>();
   diffList("emit",liveEmits,emits,d);
   diffList("mark",liveMarks,marks,d);
   return d;
  }
  static void diffList(String what,List<String> a,List<String> b,List<String> out){
   if(a.isEmpty())return;
   if(a.size()!=b.size())out.add(what+" count live="+a.size()+" replay="+b.size());
   for(int i=0;i<Math.min(a.size(),b.size());i++)if(!a.get(i).equals(b.get(i))){out.add(what+" #"+i+" live=["+a.get(i)+"] replay=["+b.get(i)+"]");break;}
  }
 }
 static Opts optsFrom(Map<String,String> meta,Opts base){
  Opts o=base;
  if(meta.containsKey("mode"))o.mode=Integer.parseInt(meta.get("mode"));
  if(meta.containsKey("w"))o.w=Integer.parseInt(meta.get("w"));
  if(meta.containsKey("h"))o.h=Integer.parseInt(meta.get("h"));
  if(meta.containsKey("limited"))o.limited=meta.get("limited").equals("1");
  if(meta.containsKey("bridge"))o.bridge=meta.get("bridge").equals("1");
  if(meta.containsKey("zone")){String[] z=meta.get("zone").split("x");o.zoneW=Integer.parseInt(z[0]);o.zoneH=Integer.parseInt(z[1]);}
  return o;
 }
 static Result run(List<String> lines,Opts o)throws Exception{
  Result r=new Result();
  Filter f=new Filter(o.mode,o.w,o.h,o.limited,o.bridge&&o.limited,(a,x,y)->r.emits.add(a+"\t"+Float.toString(x)+"\t"+Float.toString(y)));
  f.zoneW=o.zoneW;f.zoneH=o.zoneH;f.bridgeMs=o.bridgeMs;f.joinPx=o.joinPx;f.largeMajor=o.largeMajor;f.largeFrames=o.largeFrames;
  f.trace=(now,kind,slot,a,b)->r.marks.add("M\t"+now+"\t"+kind+"\t"+slot+"\t"+a+"\t"+b);
  long kern0=-1,lastKern=0,proc0=-1;
  for(String line:lines){
   if(line.isEmpty())continue;
   String[] c=line.split("\t",-1);
   switch(c[0]){
    case "#meta":
     for(String kv:c[1].split(" ")){int e=kv.indexOf('=');if(e>0)r.meta.put(kv.substring(0,e),kv.substring(e+1));}
     break;
    case "#end":
     for(String kv:Arrays.copyOfRange(c,1,c.length)){if(kv.startsWith("truncated="))r.truncated=kv.endsWith("1");}
     break;
    case "E":{
     long now=Long.parseLong(c[1]),kern=Long.parseLong(c[2]);
     int type=Integer.parseInt(c[3]),code=Integer.parseInt(c[4]),value=Integer.parseInt(c[5]);
     if(kern0<0){kern0=kern;proc0=now;}
     lastKern=kern;
     long t=o.kernelClock?proc0+(kern-kern0)/1000:now;
     r.events++;
     if(type==0&&code==3){r.drops++;break;}
     if(type==3)f.abs(code,value,t);
     if(type==0&&code==0){r.frames++;f.frame(t);}
     break;}
    case "T":{
     long now=Long.parseLong(c[1]);
     long t=o.kernelClock&&kern0>=0?proc0+(lastKern-kern0)/1000:now;
     f.expire(t);
     break;}
    case "O":{
     // Recorded device output, compared with replayed emits.
     r.liveEmits.add(c[2]+"\t"+c[3]+"\t"+c[4]);
     break;}
    case "M":
     r.liveMarks.add(line);
     break;
    case "X":
     r.end=c.length>2?c[2]:"";
     break;
    default:
     break;
   }
  }
  r.report=f.report();
  return r;
 }
 static Map<String,String> readMeta(List<String> lines){
  Map<String,String> m=new LinkedHashMap<>();
  for(String l:lines){if(l.startsWith("#meta")){for(String kv:l.split("\t",2)[1].split(" ")){int e=kv.indexOf('=');if(e>0)m.put(kv.substring(0,e),kv.substring(e+1));}break;}}
  return m;
 }
 public static void main(String[] args)throws Exception{
  boolean quiet=false;String file=null;
  for(int i=0;i<args.length;i++){   // first positional argument that is not an option value
   if(args[i].equals("--quiet"))continue;
   if(args[i].startsWith("--")){i++;continue;}
   file=args[i];break;
  }
  if(file==null){System.err.println("usage: Replay capture.tsv [options]");System.exit(2);}
  List<String> lines=Files.readAllLines(Paths.get(file),java.nio.charset.StandardCharsets.UTF_8);
  Opts o=optsFrom(readMeta(lines),new Opts());   // recorded settings first, explicit options override
  for(int i=0;i<args.length;i++){
   String a=args[i];
   switch(a){
    case "--bridge-ms":o.bridgeMs=Integer.parseInt(args[++i]);break;
    case "--join-px":o.joinPx=Integer.parseInt(args[++i]);break;
    case "--large-major":o.largeMajor=Integer.parseInt(args[++i]);break;
    case "--large-frames":o.largeFrames=Integer.parseInt(args[++i]);break;
    case "--zone-w":o.zoneW=Integer.parseInt(args[++i]);break;
    case "--zone-h":o.zoneH=Integer.parseInt(args[++i]);break;
    case "--bridge":o.bridge=args[++i].equals("1");break;
    case "--clock":o.kernelClock=args[++i].equals("kernel");break;
    case "--quiet":quiet=true;break;
    default:
   }
  }
  Result r=run(lines,o);
  System.out.println("file="+file+" events="+r.events+" frames="+r.frames+" drops="+r.drops+" truncated="+r.truncated+" end="+r.end);
  System.out.println(r.report);
  System.out.println("replay emits="+r.emits.size()+"  live emits="+r.liveEmits.size());
  List<String> d=r.diffs();
  if(d.isEmpty()){System.out.println("consistency: replay == device record");}
  else{System.out.println("differences (expected when tuning parameters):");for(String s:d)System.out.println("  "+s);}
  if(!quiet){for(String e:r.emits)System.out.println("  emit "+e);}
 }
}
