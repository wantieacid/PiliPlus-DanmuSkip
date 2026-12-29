#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <string>
// User-visible launcher. No DLL injection, hooks, autostart or background polling.
static bool launch(const std::wstring &file,const std::wstring &cwd,LPCWSTR args){
    STARTUPINFOW info{};info.cb=sizeof info;
    PROCESS_INFORMATION child{};
    auto cmd=L"\""+file+L"\" "+args;
    if(!CreateProcessW(file.c_str(),cmd.data(),nullptr,nullptr,FALSE,0,nullptr,cwd.c_str(),&info,&child))return false;
    CloseHandle(child.hThread);CloseHandle(child.hProcess);return true;
}
int WINAPI wWinMain(HINSTANCE,HINSTANCE,LPWSTR args,int){
    wchar_t path[32768];DWORD length=GetModuleFileNameW(nullptr,path,32768);
    if(!length||length>=32768)return 1;
    std::wstring base(path,length);base.resize(base.find_last_of(L"\\/"));
    auto original=base+L"\\PiliPlus.Original.exe";
    if(GetFileAttributesW(original.c_str())==INVALID_FILE_ATTRIBUTES){
        MessageBoxW(nullptr,L"未找到同目录的 PiliPlus.Original.exe。请恢复原版客户端后再试。",L"PiliPlus · 弹幕空降启动器",MB_ICONERROR);return 2;
    }
    auto helper=base+L"\\PiliSkip\\PiliSkip.exe";
    if(launch(helper,base,args))return 0;
    MessageBoxW(nullptr,L"无法启动辅助程序，本次直接打开原版客户端。",L"PiliPlus · 弹幕空降启动器",MB_ICONWARNING);
    return launch(original,base,args)?0:3;
}
