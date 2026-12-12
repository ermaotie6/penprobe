package local.pad.penprobe;

import java.io.*;

// Opt-in raw capture for debugging. Writes TSV; format documented in docs/CAPTURE_FORMAT.md.
// Never throws into the touch loop: I/O errors close the capture and are kept in `error`.
final class Capture implements Filter.Trace {
 static final long MAX_BYTES=6L<<20;
 private final Writer out;
 private final long startMs,limitMs;
 private long bytes,lastFlush;
 private int lines;
 private boolean full,closed;
 String reason="",error="";
 Capture(Writer out,String meta,long startMs,long limitMs){
  this.out=out;this.startMs=startMs;this.limitMs=limitMs;this.lastFlush=startMs;
  line("#meta\t"+clean(meta));
 }
 boolean open(){return !closed;}
 // true once the limit is hit; the caller should then end() the capture.
 boolean due(long now){
  if(closed)return false;
  if(now-startMs>=limitMs){full=true;reason="time";}
  else if(bytes>MAX_BYTES){full=true;reason="size";}
  return full;
 }
 void raw(long now,long kernUs,int type,int code,int value){
  if(closed)return;
  line("E\t"+now+"\t"+kernUs+"\t"+type+"\t"+code+"\t"+value);
 }
 void tick(long now){
  if(closed)return;
  line("T\t"+now);
  if(now-lastFlush>=1000)flush(now);
 }
 void output(long now,int action,float x,float y,int result){
  if(closed)return;
  line("O\t"+now+"\t"+action+"\t"+Float.toString(x)+"\t"+Float.toString(y)+"\t"+result);
 }
 @Override public void mark(long now,String kind,int slot,int a,int b){
  if(closed)return;
  line("M\t"+now+"\t"+kind+"\t"+slot+"\t"+a+"\t"+b);
 }
 // Ends the file. Writes an explicit truncation footer so partial data is never mistaken for complete.
 void end(long now,String why){
  if(closed)return;
  if(full&&reason.isEmpty())reason="limit";
  if(full)why=reason;
  line("X\t"+now+"\t"+clean(why));
  line("#end\tlines="+lines+"\ttruncated="+(full?1:0)+"\treason="+clean(why));
  this.reason=clean(why);
  closed=true;
  try{out.flush();out.close();}catch(IOException e){error=String.valueOf(e);}
 }
 private void flush(long now){
  try{out.flush();lastFlush=now;}catch(IOException e){error=String.valueOf(e);closed=true;}
 }
 private void line(String s){
  try{
   out.write(s);out.write('\n');
   bytes+=s.length()+1;lines++;
  }catch(IOException e){error=String.valueOf(e);closed=true;}
 }
 static String clean(String s){return s==null?"":s.replace('\t',' ').replace('\n',' ').replace('\r',' ');}
}
