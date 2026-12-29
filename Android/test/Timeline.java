package cn.piliskip.core;
import java.util.*;
import java.lang.reflect.Method;
import java.io.*;
public class Timeline {
  public static void main(String[] args)throws Exception {
    String cid="39097207720";
    Detector dm;
    try(InputStream in=new FileInputStream(args[0])){
      dm=Resolver.unpack(in,8388608,System.nanoTime()+5000000000L,s->Resolver.parseXml(s,cid));
    }
    Method m=Resolver.class.getDeclaredMethod("merge",String.class,double.class,List.class,List.class);
    m.setAccessible(true);
    System.out.println(m.invoke(null,cid,2465.0,Collections.emptyList(),dm.finish(2465.0)));
    System.out.println(m.invoke(null,cid,2465.0,Arrays.asList(new Detector.Mark(250,362,1)),dm.finish(2465.0)));
  }
}
