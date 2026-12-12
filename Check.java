package local.pad.penprobe;
class Check{
 public static void main(String[] a){
 for(int[] p:new int[][]{{0,0,0,2135},{213599,319999,3199,0},{0,319999,3199,2135},{213599,0,0,0}}){
 float[] r=MapXY.map(p[0],p[1],6,3200,2136);
 if(Math.round(r[0])!=p[2]||Math.round(r[1])!=p[3])throw new AssertionError();}
 Exception e=new IllegalArgumentException("first cause",new Exception("Remote stack trace"));
 String report=Pen.msg(new java.lang.reflect.InvocationTargetException(e));
 if(!report.contains("first cause")||!report.contains("Remote stack trace"))throw new AssertionError();
 System.out.println(report);
 }}
