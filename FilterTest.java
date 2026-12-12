package local.pad.penprobe;
class FilterTest {
 static StringBuilder log=new StringBuilder();
 static void verify(boolean yes){if(!yes)throw new AssertionError(log.toString());}
 static void event(Filter f,int t,int slot,int... vals)throws Exception{
  f.abs(47,slot,t);for(int i=0;i<vals.length;i+=2)f.abs(vals[i],vals[i+1],t);f.frame(t);
 }
 public static void main(String[] args)throws Exception{
  Filter f=new Filter(6,3200,2136,true,true,(a,x,y)->log.append(a));
  event(f,0,0,57,12,48,16,53,100000,54,150000);
  event(f,1,0,48,4);verify(log.length()==0);
  event(f,2,1,57,13,48,4,53,100000,54,150000);
  event(f,3,1,48,12);event(f,4,1,48,4,53,100500);
  verify(log.toString().equals("02"));
  event(f,5,1,57,-1);event(f,41,2,57,14,48,4,53,101000,54,150000);
  verify(f.joined==1&&log.toString().equals("022"));
  event(f,45,2,57,-1);event(f,58,2,57,15,48,3,54,200000);
  verify(log.toString().equals("02210"));
  event(f,60,2,57,-1);f.expire(110);verify(log.toString().equals("022101"));
  event(f,120,1,57,19,48,5);event(f,121,1,48,11);event(f,122,1,48,13);event(f,123,1,48,12);verify(f.cut==1&&f.active==-1);
  event(f,130,2,57,20,48,4,53,105000,54,190000);event(f,131,2,54,1000);verify(f.edges==1);
  Filter g=new Filter(6,3200,2136,true,false,(a,x,y)->{});
  event(g,0,0,57,1,48,4,53,100000,54,150000);event(g,1,0,57,-1);verify(g.active==-1);
  Filter z=new Filter(6,3200,2136,true,true,(a,x,y)->{});
  z.zoneW=34;z.zoneH=48;
  event(z,0,0,57,2,48,4,53,80000,54,235000);
  event(z,1,0,54,155000);verify(z.zoneHits==1&&z.strokes==0);
  event(z,2,1,57,3,48,4,53,80000,54,155000);
  event(z,3,1,54,230000);verify(z.strokes==1&&z.moves==1);
  event(z,4,2,57,4,48,5,53,90000,54,155000);
  event(z,5,1,57,-1);event(z,6,2,54,155050);
  verify(z.secondary==1&&z.strokes==1);
  event(z,9,1,57,5,48,4,54,231000);
  verify(z.joined==1&&z.active==1);
  event(z,10,1,57,-1);z.expire(60);
  event(z,62,2,54,155200);verify(z.active==-1);
  event(z,63,1,57,7,48,3,53,80000,54,221000);verify(z.zoneHits==2);
  z.zoneW=0;event(z,64,3,57,8,48,3,53,80000,54,221000);verify(z.strokes==2);
  System.out.println(z.report());
  System.out.println("OK "+f.report());
 }
}
