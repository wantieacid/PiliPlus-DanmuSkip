#include "detect.hpp"
#include <chrono>
#include <iostream>
#include <string>
#include <cstdlib>

static int checks=0;
static void test(bool ok,const char* name) {
    ++checks;
    if (!ok) { std::cerr << "FAILED " << name << '\n'; std::exit(1); }
}
using List = std::initializer_list<const char*>;
static auto events(double t,List samples,double duration=0.) {
    Detector d;
    int id=0;
    for (auto s:samples) { d.add(t,std::to_string(++id),s); t+=1.2; }
    return d.finish(duration);
}
static void yes(const char* name,double t,int end,List samples) {
    auto m=events(t,samples);
    test(m.size()==1 && m[0].end==end && m[0].start>=t && m[0].start<t+3 && m[0].votes>=2,name);
}
static void no(const char* name,double t,List samples) {
    test(events(t,samples).empty(),name);
}
int main() {
    yes("compact",361,425,{"705工程","0705工程"});
    yes("clock",361,425,{"空降 7：05","07:05"});
    yes("chinese",261,350,{"感谢伍伍零工程","空降五分五十秒"});
    yes("chinese tens",451,610,{"跳伞十分十秒","坐标１０１０"});
    yes("sf",605,682,{"SF1122","1122工程"});
    yes("zero",196,290,{"折跃坐标洞四五洞","空降4:50"});
    yes("median",190,242,{"空降4:03","0401工程","坐标402"});
    yes("weak 3",361,425,{"今天吃了705个饺子","我的航班是705","0705快跑"});
    yes("weak 4",361,425,{"705哈哈","705哈哈","705哈哈","0705哈哈"});
    yes("early ad",3,65,{"广告空降1:05","0105工程","1:05"});
    yes("same guide 3",361,425,{"705工程","705工程","705工程"});
    no("single",361,{"705工程"});
    no("weak 2",361,{"今天吃了705个饺子","航班705"});
    no("weak duplicate",361,{"705","705","705","705","705"});
    no("punctuation",361,{"705！","705","705。","705~"});
    no("opening",1,{"705工程","空降1:05","105工程","坐标105"});
    no("spam year",1150,{"2024","2024年","2024打卡","2024报到","我在2024"});
    no("price",375,{"710元","710块","710美元","￥710"});
    no("size",375,{"710mm","710米","710斤","710公斤"});
    no("model",375,{"a710","GTX710","型号710","710p"});
    no("negative",375,{"别空降710","不用跳710工程","没广告空降7:10"});
    no("not ad",375,{"名场面空降710","正片空降7:10","快进到710高能"});
    no("invalid",375,{"空降7:70","770工程","7:70"});
    no("too late",422,{"空降7:05","705工程","7:05"});
    no("too far",30,{"空降7:05","705工程","7:05"});
    no("different",375,{"空降7:10","715工程","7:19"});
    no("multiple",375,{"空降7:10再看7:45","710工程快进740"});
    no("decimal",375,{"7.10","价格7.10","7.10块"});
    no("UID text cap",375,{"空降7:10",std::string(400,'1').c_str()});
    test(events(360,{"705工程","空降7:05"},425).empty(),"duration");
    Detector d;
    d.add(361,"a","705工程");
    d.add(362,"a","空降7:05");
    d.add(363,"","空降7:05");
    d.add(364,"0","空降7:05");
    d.add(384,"b","空降7:05");
    test(d.finish(450).empty(),"uid and time spread");
    d.add(360,"c","坐标705");
    d.add(220,"d","505工程");
    d.add(221,"b","空降5:05");
    auto m=d.finish(900);
    test(m.size()==2 && m[0].end==305 && m[1].end==425 && m[1].votes==2,"unordered");
    test(d.finish(900).size()==2,"repeat");
    Detector early;
    for (int t:{100,106,108,110,111,111,114,115,116,117,118})
        early.add(t,std::to_string(t),t==110?"空降3:00":"300工程");
    auto earlyMarks=early.finish(0);
    test(earlyMarks.size()==1 && earlyMarks[0].start==111,"early warning and late replies");
    Detector many;
    auto start=std::chrono::steady_clock::now();
    for (int i=0;i<100000;++i) {
        many.add(361+i*.0001,"a",i%2?"这期视频真的很有意思":"我直接哈哈哈哈哈哈哈");
    }
    many.add(366,"1","空降7:05"); many.add(365,"2","705工程");
    test(many.finish(0).size()==1,"stress");
    auto us=std::chrono::duration_cast<std::chrono::microseconds>(std::chrono::steady_clock::now()-start);
    std::cout << checks << " checks passed. 100k unrelated short comments + 2 cues: " << us.count() << " us\n";
}
