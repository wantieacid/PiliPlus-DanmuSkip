#define _WIN32_WINNT 0x0A00
#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <winsock2.h>
#include <windows.h>
#include <winhttp.h>
#include <tlhelp32.h>
#include <zlib.h>
#include <json/json.h>
#include <atomic>
#include <charconv>
#include <chrono>
#include <deque>
#include <future>
#include <map>
#include <mutex>
#include <thread>
#include <fstream>
#include <filesystem>
#include <iostream>
#include "detect.hpp"
using namespace std;
using namespace std::chrono;
using sv=string_view;
namespace fs=std::filesystem;
constexpr unsigned short port=38765;
atomic<unsigned> queries{},hits{},communityCount{},dmCount{},failed{},dmOk{},sbOk{};
string encode(const Json::Value &j){
    Json::StreamWriterBuilder w; w["indentation"]=""; w["precision"]=10;
    return Json::writeString(w,j);
}
Json::Value decode(const string &s){
    Json::CharReaderBuilder b; b["stackLimit"]=32; b["failIfExtra"]=true;
    unique_ptr<Json::CharReader> r(b.newCharReader());Json::Value j;
    if(!r->parse(s.data(),s.data()+s.size(),&j,nullptr))return {};
    return j;
}
wstring widen(const string& s){return wstring(s.begin(),s.end());}
struct Http {
    HINTERNET x;
    ~Http(){if(x)WinHttpCloseHandle(x);}
    operator HINTERNET()const{return x;}
};
struct Reply {DWORD status=0; string data;};
string unpack(const string& raw,int mode,size_t maxLen){
    z_stream s{};
    if(inflateInit2(&s,mode)!=Z_OK)return {};
    s.next_in=(Bytef*)raw.data(); s.avail_in=raw.size();
    int rc=Z_OK;string out;
    while(rc==Z_OK){
        unsigned char buf[32768];s.next_out=buf;s.avail_out=sizeof buf;
        rc=inflate(&s,Z_NO_FLUSH);
        out.append((char*)buf,sizeof buf-s.avail_out);
        if(out.size()>maxLen){rc=Z_BUF_ERROR;break;}
    }
    inflateEnd(&s);
    return rc==Z_STREAM_END?out:string{};
}
Reply fetch(const wchar_t* host,const string& path,size_t cap,bool sponsor=false){
    static Http session{WinHttpOpen(L"Mozilla/5.0 (Windows NT 10.0; Win64; x64) PiliPlus-Danmu/1.0",WINHTTP_ACCESS_TYPE_NO_PROXY,nullptr,nullptr,0)};
    if(!session.x)return {};
    Http conn{WinHttpConnect(session,host,INTERNET_DEFAULT_HTTPS_PORT,0)};
    if(!conn.x)return {};
    Http req{WinHttpOpenRequest(conn,L"GET",widen(path).c_str(),nullptr,nullptr,nullptr,WINHTTP_FLAG_SECURE)};
    if(!req.x)return {};
    WinHttpSetTimeouts(req,1300,1800,1600,2300);
    DWORD policy=WINHTTP_OPTION_REDIRECT_POLICY_DISALLOW_HTTPS_TO_HTTP;
    WinHttpSetOption(req,WINHTTP_OPTION_REDIRECT_POLICY,&policy,sizeof policy);
    DWORD redirects=3; WinHttpSetOption(req,WINHTTP_OPTION_MAX_HTTP_AUTOMATIC_REDIRECTS,&redirects,sizeof redirects);
    DWORD features=WINHTTP_DISABLE_COOKIES|WINHTTP_DISABLE_AUTHENTICATION;
    WinHttpSetOption(req,WINHTTP_OPTION_DISABLE_FEATURE,&features,sizeof features);
    const auto headers=sponsor?L"Origin: PiliPlus\r\nx-ext-version: 2.2.2\r\nAccept: application/json\r\n":L"Referer: https://www.bilibili.com/\r\n";
    if(!WinHttpSendRequest(req,headers,DWORD(-1),nullptr,0,0,0)||!WinHttpReceiveResponse(req,nullptr))return {};
    DWORD status=0, len=sizeof status;
    if(!WinHttpQueryHeaders(req,WINHTTP_QUERY_STATUS_CODE|WINHTTP_QUERY_FLAG_NUMBER,nullptr,&status,&len,nullptr)||status!=200)return {status,{}};
    string raw;char buf[16384];
    for(;;){
        DWORD n=0;if(!WinHttpReadData(req,buf,sizeof buf,&n))return {};
        if(!n)break;
        if(raw.size()+n>cap)return {};
        raw.append(buf,n);
    }
    if(!raw.empty() && raw.front()!='<' && raw.front()!='[' && raw.front()!='{'){
        auto out=unpack(raw,15+32,cap);
        if(out.empty())out=unpack(raw,-15,cap);
        if(!out.empty())raw=move(out);
    }
    return {status,move(raw)};
}
struct Danmu {Detector d; int count=0;};
Danmu parseXml(sv xml,const string &cid){
    Danmu dm;
    if(xml.find("<chatid>"+cid+"</chatid>")==sv::npos||xml.find("</i>")==sv::npos)return dm;
    // Read only the fixed d/p fields in the public Bilibili XML. No DTD or external entities.
    size_t pos=0;
    while(dm.count<60000 && (pos=xml.find("<d p=\"",pos))!=sv::npos){
        pos+=6;
        auto last=xml.find('"',pos), t=xml.find('>',last), stop=xml.find("</d>",t);
        if(stop==sv::npos)break;
        sv p=xml.substr(pos,last-pos),msg=xml.substr(t+1,stop-t-1);
        pos=stop+4; if(p.size()>255||msg.size()>288)continue;
        sv fields[7];int i=0;
        for(;i<7;i++){auto comma=p.find(',');if(comma==sv::npos)break; fields[i]=p.substr(0,comma);p.remove_prefix(comma+1);}
        if(i!=7||fields[1].size()!=1||fields[1][0]<'1'||fields[1][0]>'6')continue;
        double at=0;
        if(from_chars(fields[0].data(),fields[0].data()+fields[0].size(),at).ec!=errc())continue;
        dm.d.add(at,fields[6],msg);dm.count++;
    }
    return dm;
}
struct Community {vector<Mark> ads;double duration=0;bool ok=false;};
Community lookup(const string &bv,const string &cid){
    Community out;
    auto r=fetch(L"bsb.prts.cc","/api/skipSegments?videoID="+bv+"&cid="+cid,256*1024,true);
    if(r.status==404){out.ok=true;return out;}
    auto arr=decode(r.data);if(!arr.isArray()||arr.size()>512)return out;
    out.ok=true;
    for(auto &j:arr){
        if(!j.isObject()||!j["cid"].isConvertibleTo(Json::stringValue)||j["cid"].asString()!=cid)continue;
        double dur=j["videoDuration"].isNumeric()?j["videoDuration"].asDouble():0;
        if(dur>0 && dur<86400)out.duration=dur;
        auto &s=j["segment"];
        if(j["category"]!="sponsor"||j["actionType"]!="skip"||!s.isArray()||s.size()!=2||
           !s[0].isNumeric()||!s[1].isNumeric())continue;
        double a=s[0].asDouble(),b=s[1].asDouble();
        int votes=j["votes"].isInt()?j["votes"].asInt():0;
        if(a>=0&&b-a>=1&&b-a<=360&&votes>=0&&(!dur||b<=dur+1)&&(!dur||b-a<dur*0.95))
            out.ads.push_back({a,b,votes});
    }
    return out;
}
double getDuration(const string& bv,const string& cid){
    auto r=fetch(L"api.bilibili.com","/x/player/pagelist?bvid="+bv,1024*1024);
    auto j=decode(r.data);
    if(j.isObject()&&j["data"].isArray())
        for(auto &v:j["data"])if(v.isObject()&&v["cid"].isConvertibleTo(Json::stringValue)&&v["cid"].asString()==cid&&v["duration"].isNumeric())
            return v["duration"].asDouble();
    return 0;
}
bool overlaps(const vector<Mark>& list,Mark m){
    for(auto x:list)if(x.end+3>=m.start&&m.end+3>=x.start)return true;
    return false;
}
string resolve(string bv,string cid){
    auto start=steady_clock::now();
    auto sb=async(launch::async,[=](){try{return lookup(bv,cid);}catch(...){return Community{};}});
    Danmu dm;
    try{auto r=fetch(L"comment.bilibili.com","/"+cid+".xml",8*1024*1024);dm=parseXml(r.data,cid);}catch(...){}
    auto c=sb.get();if(c.ok)sbOk++;if(dm.count)dmOk++;
    if(!c.ok&&!dm.count)failed++;
    double dur=c.duration;
    if(dur<=0&&(!c.ads.empty()||!dm.d.finish(0).empty())&&steady_clock::now()-start<4600ms)
        try{dur=getDuration(bv,cid);}catch(...){}
    auto marks=dm.d.finish(dur);
#ifdef CHECK
    cout<<"comments="<<dm.count<<" communityOK="<<c.ok<<" duration="<<dur<<" dm=";
    for(auto m:marks)cout<<m.start<<"->"<<m.end<<" ("<<m.votes<<") ";
    cout<<endl;
#endif
    vector<Mark> accepted;
    Json::Value result(Json::arrayValue);
    auto add=[&](Mark m,bool local){
        if(accepted.size()>=12||overlaps(accepted,m)||dur<=0||m.start<0||m.end>dur+1||m.end-m.start>=dur*0.95)return;
        accepted.push_back(m);Json::Value j;
        j["cid"]=cid;j["category"]="sponsor";j["actionType"]="skip";
        j["segment"].append(m.start);j["segment"].append(min(dur,m.end));
        j["UUID"]=string(local?"danmu-":"community-")+cid+"-"+to_string(accepted.size());
        j["videoDuration"]=dur;j["votes"]=m.votes;result.append(j);
        if(local)dmCount++;else communityCount++;
    };
    for(auto m:c.ads)add(m,false);
    for(auto m:marks)add(m,true);
    return encode(result);
}
#ifdef CHECK
int main(int argc,char** argv){
    if(argc!=3)return 2;
    cout<<resolve(argv[1],argv[2])<<endl;
}
#endif

#ifndef CHECK
struct Cached {
    string key;
    steady_clock::time_point expiry;
    shared_future<string> answer;
};
deque<Cached> cache;
mutex lockCache;
string cached(const string& bv,const string& cid){
    string key=bv+"-"+cid;
    shared_future<string> f;
    {
        lock_guard<mutex> guard(lockCache);
        auto now=steady_clock::now();
        while(!cache.empty()&&cache.front().expiry<=now)cache.pop_front();
        for(auto &e:cache)if(e.key==key){hits++;f=e.answer;break;}
        if(!f.valid()){
            if(cache.size()>=48)cache.pop_front();
            queries++;
            f=async(launch::async,[bv,cid](){try{return resolve(bv,cid);}catch(...){failed++;return string("[]");}}).share();
            cache.push_back({key,now+5min,f});
        }
    }
    return f.wait_for(7200ms)==future_status::ready?f.get():"[]";
}
string header(const string &lines,const string &field){
    auto i=lines.find("\r\n"+field+":");
    if(i==string::npos)return "";
    i+=3+field.size();i=lines.find_first_not_of(" \t",i);
    if(i==string::npos)return "";
    return lines.substr(i,lines.find("\r\n",i)-i);
}
bool videoId(const string& b,const string& c){
    if(b.size()!=12||b.substr(0,2)!="BV"||c.empty()||c.size()>18||c[0]=='0')return false;
    return b.find_first_not_of("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789")==string::npos &&
        c.find_first_not_of("0123456789")==string::npos;
}
void serve(SOCKET sock){
    DWORD timeout=1800;
    setsockopt(sock,SOL_SOCKET,SO_RCVTIMEO,(char*)&timeout,sizeof timeout);
    setsockopt(sock,SOL_SOCKET,SO_SNDTIMEO,(char*)&timeout,sizeof timeout);
    auto sendResult=[&](string body,string status="200 OK"){
        string s="HTTP/1.1 "+status+"\r\nContent-Type: application/json; charset=utf-8\r\nConnection: close\r\nCache-Control: no-store\r\nContent-Length: "+to_string(body.size())+"\r\n\r\n"+body;
        for(int i=0;i<(int)s.size();){
            int n=send(sock,s.data()+i,(int)s.size()-i,0); if(n<=0)break; i+=n;
        }
    };
    string msg;
    while(msg.find("\r\n\r\n")==string::npos){
        char buf[2048];int n=recv(sock,buf,sizeof buf,0);
        if(n<=0||msg.size()+n>16384)return;
        msg.append(buf,n);
    }
    auto a=msg.find(' '),b=msg.find(' ',a+1);
    if(a==string::npos||b==string::npos)return;
    auto url=msg.substr(a+1,b-a-1);auto q=url.find('?');auto path=url.substr(0,q);
    auto headers=msg.substr(b,msg.find("\r\n\r\n")-b+2);
    for(char& ch:headers)if(ch>='A'&&ch<='Z')ch+=32;
    string origin=header(headers,"origin");
    if(header(headers,"host")!="127.0.0.1:38765"||(!origin.empty()&&origin!="piliplus")||!header(headers,"sec-fetch-site").empty()){
        sendResult("{}","403 Forbidden");return;
    }
    if(msg.substr(0,a)!="GET"){sendResult("{}","405 Method Not Allowed");return;}
    if(path=="/api/ready"){sendResult("{}");return;}
    if(path=="/health"){
        Json::Value v;
        v["requests"]=queries.load();v["cacheHits"]=hits.load();v["unavailable"]=failed.load();
        v["danmuFetched"]=dmOk.load();v["communityFetched"]=sbOk.load();
        v["danmuSegments"]=dmCount.load();v["communitySegments"]=communityCount.load();
        sendResult(encode(v));return;
    }
    if(path!="/api/skipSegments"||q==string::npos){sendResult("{}","404 Not Found");return;}
    string bv,cid;
    for(auto i=q+1;i<url.size();){
        auto j=url.find('&',i);
        auto pair=url.substr(i,j-i);
        if(pair.substr(0,8)=="videoID=")bv=pair.substr(8);
        if(pair.substr(0,4)=="cid=")cid=pair.substr(4);
        if(j==string::npos)break;
        i=j+1;
    }
    if(!videoId(bv,cid)){sendResult("[]","400 Bad Request");return;}
    sendResult(cached(bv,cid));
}
atomic<int> active{};
void listenLoop(SOCKET listener){
    while(true){
        SOCKET sock=accept(listener,nullptr,nullptr);
        if(sock==INVALID_SOCKET)break;
        if(active>=5){closesocket(sock);continue;}
        active++;
        try{
            thread([sock](){
                try{serve(sock);}catch(...){}
                shutdown(sock,SD_SEND);closesocket(sock);active--;
            }).detach();
        }catch(...){active--;closesocket(sock);}
    }
}
SOCKET beginServer(){
    WSADATA w{}; if(WSAStartup(MAKEWORD(2,2),&w))return INVALID_SOCKET;
    SOCKET s=socket(AF_INET,SOCK_STREAM,IPPROTO_TCP); if(s==INVALID_SOCKET)return s;
    BOOL exclusive=TRUE;
    setsockopt(s,SOL_SOCKET,SO_EXCLUSIVEADDRUSE,(char*)&exclusive,sizeof exclusive);
    sockaddr_in addr{};addr.sin_family=AF_INET;addr.sin_port=htons(port);addr.sin_addr.s_addr=htonl(INADDR_LOOPBACK);
    if(::bind(s,(sockaddr*)&addr,sizeof addr)||listen(s,8)){closesocket(s);return INVALID_SOCKET;}
    thread(listenLoop,s).detach(); return s;
}
wstring quote(const fs::path& p){return L"\""+p.wstring()+L"\"";}
HANDLE child(const fs::path& exe,wstring args,bool hidden){
    STARTUPINFOW si{}; si.cb=sizeof si;
    PROCESS_INFORMATION pi{};
    wstring cmd=quote(exe)+L" "+args;
    if(!CreateProcessW(exe.c_str(),cmd.data(),nullptr,nullptr,FALSE,hidden?CREATE_NO_WINDOW:0,nullptr,exe.parent_path().c_str(),&si,&pi))return nullptr;
    CloseHandle(pi.hThread);return pi.hProcess;
}
HANDLE findPlayer(const fs::path& app){
    auto snap=CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS,0);
    if(snap==INVALID_HANDLE_VALUE)return nullptr;
    PROCESSENTRY32W e{};e.dwSize=sizeof e;
    HANDLE found=nullptr;
    if(Process32FirstW(snap,&e))do{
        if(_wcsicmp(e.szExeFile,app.filename().c_str()))continue;
        auto h=OpenProcess(SYNCHRONIZE|PROCESS_QUERY_LIMITED_INFORMATION,FALSE,e.th32ProcessID);
        if(h){
            wchar_t buf[32768]; DWORD n=32768;
            if(QueryFullProcessImageNameW(h,0,buf,&n)&&!_wcsicmp(buf,app.c_str())){found=h;break;}
            CloseHandle(h);
        }
    }while(Process32NextW(snap,&e));
    CloseHandle(snap);return found;
}
int alert(const wchar_t* s){MessageBoxW(nullptr,s,L"PiliPlus · 弹幕空降",MB_OK|MB_ICONWARNING);return 1;}
bool configure(const fs::path& dir){
    auto marker=dir/L"configured.flag";
    if(fs::exists(marker))return true;
    wchar_t sys[MAX_PATH];GetSystemDirectoryW(sys,MAX_PATH);
    auto ps=fs::path(sys)/L"WindowsPowerShell/v1.0/powershell.exe";
    auto h=child(ps,L"-NoProfile -NonInteractive -File "+quote(dir/L"Settings.ps1")+L" -Action Install",true);
    if(!h)return false;
    WaitForSingleObject(h,INFINITE);DWORD code=1;GetExitCodeProcess(h,&code);CloseHandle(h);
    if(code)return false;
    ofstream f(marker); f<<"1";f.close();return f.good();
}
BOOL CALLBACK focusPlayer(HWND wnd, LPARAM param){
    DWORD pid=0; GetWindowThreadProcessId(wnd,&pid);
    if(pid!=static_cast<DWORD>(param)||GetWindow(wnd,GW_OWNER))return TRUE;
    wchar_t name[256]={};GetClassNameW(wnd,name,256);
    if(!IsWindowVisible(wnd)&&wcsstr(name,L"FLUTTER")==nullptr)return TRUE;
    if(IsIconic(wnd)||!IsWindowVisible(wnd))ShowWindowAsync(wnd,SW_RESTORE);
    SetForegroundWindow(wnd);return FALSE;
}
void bringForward(HANDLE running,const fs::path& player,const wstring& args){
    if(args.empty()){
        EnumWindows(focusPlayer,GetProcessId(running));return;
    }
    // Let PiliPlus handle its own app-link forwarding through SendAppLinkToInstance.
    auto next=child(player,args,false);
    if(next)CloseHandle(next);
}
int run(wstring arg){
    wchar_t self[32768];GetModuleFileNameW(nullptr,self,32768);
    fs::path dir=fs::path(self).parent_path();
    fs::path app=dir.parent_path()/L"PiliPlus.Original.exe";
    if(!fs::exists(app)){
        app=dir.parent_path()/L"piliplus.exe";
        // The pre-integration fallback is intentionally restricted to the original executable.
        if (fs::exists(dir/L"native-launcher.flag"))return alert(L"原版 PiliPlus.Original.exe 缺失，请恢复原版。");
    }
    if(arg==L"--test-server"){
        if(beginServer()==INVALID_SOCKET)return 2;
        HANDLE done=CreateEventW(nullptr,TRUE,FALSE,L"Local\\PiliSkip.Test.Done.38765");
        WaitForSingleObject(done,180000);ExitProcess(0);
    }
    if(!fs::exists(app))return alert(L"未找到上一级目录里的 piliplus.exe。");
    bool prepare=arg==L"--prepare";
    HANDLE h=findPlayer(app);
    if(prepare&&h){WaitForSingleObject(h,INFINITE);CloseHandle(h);h=nullptr;}
    auto mutex=CreateMutexW(nullptr,FALSE,L"Local\\PiliSkip.Setup.38765");
    DWORD status=WaitForSingleObject(mutex,20000);
    if(status!=WAIT_OBJECT_0&&status!=WAIT_ABANDONED)return 2;
    if(h)CloseHandle(h);
    h=findPlayer(app);
    if(prepare){
        bool ok=!h&&configure(dir);
        ReleaseMutex(mutex);return ok?0:3;
    }
    HANDLE single=CreateMutexW(nullptr,TRUE,L"Local\\PiliSkip.Server.38765");
    if(!single||GetLastError()==ERROR_ALREADY_EXISTS){
        ReleaseMutex(mutex);
        if(h)bringForward(h,app,arg);
        else return alert(L"已有其他版本的辅助程序运行。请完全退出客户端后再试。");
        return 0;
    }
    if(h&&!fs::exists(dir/L"configured.flag")){
        ReleaseMutex(mutex);
        return alert(L"请先完全退出 PiliPlus，再从“PiliPlus 弹幕空降”打开。当前播放不会中断。");
    }
    if(beginServer()==INVALID_SOCKET){
        ReleaseMutex(mutex);
        return alert(L"本机端口 38765 被占用，弹幕空降不可用。请确认占用者，或直接打开同目录的 PiliPlus.Original.exe。");
    }
    if(!h&&!configure(dir)){
        ReleaseMutex(mutex);
        return alert(L"未能配置空降助手。请完全退出 PiliPlus 后重试，或参照说明手动设置。");
    }
    if(!h)h=child(app,arg,false);else bringForward(h,app,arg);
    ReleaseMutex(mutex);
    if(!h)return alert(L"PiliPlus 启动失败。");
    WaitForSingleObject(h,INFINITE);CloseHandle(h);
    ExitProcess(0);
}
int WINAPI wWinMain(HINSTANCE,HINSTANCE,LPWSTR cmd,int){
    try{ExitProcess(run(cmd));}catch(...){ExitProcess(5);}
}
#endif

