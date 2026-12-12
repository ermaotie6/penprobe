package local.pad.penprobe;
public class MapXY {
 public static float[] map(int x,int y,int mode,int w,int h){
  float a=x/213599f,b=y/319999f,u=(mode&4)==0?a:b,v=(mode&4)==0?b:a;
  return new float[]{((mode&1)==1?1-u:u)*(w-1),((mode&2)==2?1-v:v)*(h-1)};
 }
}
