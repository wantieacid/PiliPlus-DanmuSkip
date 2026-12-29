package cn.piliskip.core;
import java.lang.reflect.*;
import java.io.*;
public class FetchTest {
  public static void main(String[] args)throws Exception {
    Method get=Resolver.class.getDeclaredMethod("get",String.class,boolean.class,int.class,long.class,Resolver.ReaderTask.class);
    get.setAccessible(true);
    final String cid="39097207720",bv="BV1jCJs6UE9S";
    long t=System.nanoTime();
    Detector d=(Detector)get.invoke(null,"https://comment.bilibili.com/"+cid+".xml",false,8*1024*1024,t+4600000000L,
      (Resolver.ReaderTask<Detector>)in->Resolver.parseXml(in,cid));
    System.out.println("Direct Java XML votes "+d.finish(2465).get(0).votes);
    String s=(String)get.invoke(null,"https://bsb.prts.cc/api/skipSegments?videoID="+bv+"&cid="+cid,true,256*1024,System.nanoTime()+4600000000L,
      (Resolver.ReaderTask<String>)in->new String(in.readAllBytes(),"UTF-8"));
    System.out.println("Community response "+s.contains(cid)+" sponsor "+s.contains("sponsor"));
    s=(String)get.invoke(null,"https://api.bilibili.com/x/player/pagelist?bvid="+bv,false,1024*1024,System.nanoTime()+4600000000L,
      (Resolver.ReaderTask<String>)in->new String(in.readAllBytes(),"UTF-8"));
    System.out.println("Bili metadata "+s.contains(cid)+" duration "+s.contains("2465"));
  }
}
