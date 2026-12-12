package local.pad.penprobe;
class Replay04 {
 static Filter make(){Filter f=new Filter(6,3200,2136,true,true,(a,x,y)->System.out.printf("action=%d at %.0f %.0f%n",a,x,y));f.zoneW=34;f.zoneH=48;return f;}
 static void add(Filter f,int s,int m,int x,int y,long t)throws Exception{f.abs(47,s,t);f.abs(57,10+s,t);f.abs(48,m,t);f.abs(54,x*100,t);f.abs(53,(2135-y)*100,t);}
 public static void main(String[] args)throws Exception{
 System.out.println("Outside to inside"); Filter f=make();add(f,0,3,1900,1400,0);f.frame(0);f.abs(54,235000,10);f.frame(10);System.out.println(f.report());
 System.out.println("Same frame"); f=make();add(f,0,3,1900,1400,0);add(f,1,5,1500,900,0);f.frame(0);f.abs(54,151000,9);f.frame(9);System.out.println("active="+f.active+" pen ignored="+f.slots[1].palm);
 System.out.println("Finger first");f=make();add(f,0,3,1900,1400,0);f.frame(0);add(f,1,5,1500,900,9);f.frame(9);f.abs(47,0,16);f.abs(57,-1,16);f.frame(16);f.expire(80);f.abs(47,1,90);f.abs(54,160000,90);f.frame(90);System.out.println("after lift "+f.report()+" pen ignored="+f.slots[1].palm);
 System.out.println("Pen first");f=make();add(f,0,5,1500,900,0);f.frame(0);add(f,1,3,1900,1400,9);f.frame(9);f.abs(47,0,15);f.abs(54,151000,15);f.frame(15);System.out.println(f.report());
 }}
