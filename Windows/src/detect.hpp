#pragma once
#include <algorithm>
#include <array>
#include <cmath>
#include <functional>
#include <initializer_list>
#include <string_view>
#include <vector>

struct Mark { double start, end; int votes; };

// Feed one instance per video. Never retain the source strings, video, or user IDs.
class Detector {
    using S = std::u32string_view;
    struct Hint {
        double at;
        std::size_t user, wording;
        int target;
        bool guide, clock, ad;
    };
    std::vector<Hint> hints;
    static bool has(S s, std::initializer_list<S> words) {
        for (S w : words) if (s.find(w) != S::npos) return true;
        return false;
    }
    static bool starts(S s, std::initializer_list<S> words) {
        for (S w : words) if (s.substr(0,w.size()) == w) return true;
        return false;
    }
    static bool ends(S s, std::initializer_list<S> words) {
        for (S w : words)
            if (s.size() >= w.size() && s.substr(s.size()-w.size()) == w) return true;
        return false;
    }
    static int digit(char32_t c) {
        if (c <= 127) return c >= '0' && c <= '9' ? int(c-'0') : -1;
        switch (c) {
            case U'〇': case U'零': case U'洞': case U'○': return 0;
            case U'一': case U'壹': case U'幺': return 1;
            case U'二': case U'贰': case U'两': return 2;
            case U'三': case U'叁': return 3;
            case U'四': case U'肆': return 4;
            case U'五': case U'伍': return 5;
            case U'六': case U'陆': return 6;
            case U'七': case U'柒': case U'拐': return 7;
            case U'八': case U'捌': return 8;
            case U'九': case U'玖': return 9;
            default: return -1;
        }
    }
    // Read only short comments. Skip malformed UTF-8 instead of repairing a timestamp.
    static S normalize(std::string_view raw, std::array<char32_t,96>& buf) {
        std::size_t n = 0;
        bool number = false;
        for (std::size_t i=0; i<raw.size();) {
            unsigned char lead = raw[i++];
            char32_t c = lead;
            if (lead >= 128) {
                if (lead < 194 || lead > 244) return {};
                int count = lead < 224 ? 1 : lead < 240 ? 2 : 3;
                c &= 127u >> (count+1);
                if (i+count > raw.size()) return {};
                for (int j=0;j<count;j++) {
                    unsigned char tail = raw[i++];
                    if ((tail & 192) != 128) return {};
                    c = (c << 6) | (tail & 63);
                }
                if ((count==2 && c<2048) || (count==3 && c<65536) ||
                    (c>=0xd800 && c<=0xdfff) || c>0x10ffff) return {};
                if (c >= 0xff01 && c <= 0xff5e) c -= 0xfee0;
                if (c == 0x200b || c == 0xfeff) continue;
            }
            if (c <= 32 || c == 0x3000) continue;
            if (n == buf.size()) return {};
            if (c >= 'A' && c <= 'Z') c += 32;
            if (c == U'拾') c = U'十';
            number |= digit(c) >= 0 || c==U'十';
            buf[n++] = c;
        }
        if (!number) return {};
        while (n && S(U"!!?。~.,、…?！").find(buf[n-1]) != S::npos) --n;
        return S(buf.data(),n);
    }
    static int readNumber(S s, std::size_t& i) {
        const auto start = i;
        int v=0;
        while (i<s.size() && digit(s[i])>=0) {
            if (i-start < 4) v=v*10+digit(s[i]);
            ++i;
        }
        if (i<s.size() && s[i]==U'十' && i-start<=1) {
            v = (i==start ? 1 : v)*10;
            ++i;
            if (i<s.size() && digit(s[i])>=0) v+=digit(s[i++]);
        }
        return i==start || i-start>4 ? -1 : v;
    }
    static bool extract(S s, Hint& h) {
        for (std::size_t i=0; i<s.size();) {
            if (digit(s[i])<0 && s[i]!=U'十') { ++i; continue; }
            const auto begin = i;
            int val = readNumber(s,i);
            if (val<0) return false;
            const auto width=i-begin;
            const bool stamp = i<s.size() && (s[i]==':' || s[i]==U'分' || s[i]=='.');
            int mm, ss;
            bool dot=false;
            if (stamp) {
                auto sep=s[i++];
                dot = sep=='.';
                if (width>3 || val>99) return false;
                if (sep==U'分' && i<s.size() && s[i]==U'钟') ++i;
                const auto p=i;
                mm=val;
                ss=readNumber(s,i);
                if (ss<0 || ss>59 || (sep!=U'分' && i-p!=2)) return false;
                if (i<s.size() && s[i]==U'秒') ++i;
            } else {
                if (width<3 || s.substr(begin,width).find(U'十')!=S::npos) continue;
                mm=val/100; ss=val%100;
                if (ss>59) return false;
            }
            S before=s.substr(0,begin), after=s.substr(i);
            if (ends(before,{U"元",U"￥",U"¥",U"$",U"第",U"价格",U"售价",U"型号",U"预算",U"公元",U"花了"}) ||
                starts(after,{U"年",U"月",U"元",U"块",U"万",U"亿",U"刀",U"美元",U"人民币",U"人",U"次",U"米",U"公里",U"斤",U"公斤",U"分",U"秒",U"帧",U"p",U"k",U"hz",U"g",U"w",U"mb",U"tb",U"mah",U"mm",U"%",U":"})) return false;
            while (!before.empty() && S(U":,→至到-").find(before.back())!=S::npos)
                before.remove_suffix(1);
            bool guide=ends(before,{U"空降",U"空降兵",U"跳伞",U"快进",U"指路",U"传送",U"坐标",U"跳到",U"跳",U"跳过",U"跳转",U"直达",U"拉",U"拖",U"折跃",U"跃迁",U"降落",U"sf",U"广告结束",U"恰饭结束"}) ||
                       starts(after,{U"工程",U"认证",U"指挥部",U"空降",U"跳伞",U"传送门",U"航班",U"号机长",U"导航",U"不用谢",U"不谢"});
            if (!guide && !before.empty() && before.back()>='a' && before.back()<='z') return false;
            if (dot && !guide) return false;
            if (!stamp && !guide && ((val>=1900 && val<=2099) || val==233 || val==2333 ||
                val==520 || val==521 || val==1314 || val==114 || val==514 || val==404 ||
                val==250 || val==110 || val==120 || val==123 || val==1234 || val==1024 ||
                val==911 || val%111==0 || val%1111==0)) return false;
            if (h.target || (!mm && !ss)) return false;
            h.target=mm*60+ss; h.guide=guide; h.clock=stamp && !dot;
        }
        if (!h.target || h.target-h.at<8 || h.target-h.at>180) return false;
        if (has(s,{U"别跳",U"不要跳",U"不用跳",U"别空降",U"不要空降",U"别信",U"别去",U"假的",U"不是广告",U"没广告",U"没有广告",U"不是恰饭",U"空降成功",U"安全着陆",U"欢迎回来",U"省流",U"高能",U"名场面",U"剧透",U"片头",U"片尾",U"正片",U"精彩",U"回放",U"循环",U"生日",U"打卡",U"报到"})) return false;
        h.ad=has(s,{U"广告",U"广子",U"恰饭",U"商单",U"赞助",U"推广",U"口播"});
        return true;
    }
public:
    void add(double at, std::string_view uid, std::string_view text) {
        if (hints.size()>=4096 || text.empty() || text.size()>288 || uid.empty() ||
            uid=="0" || uid.size()>128 || !(at>=0 && at<6000)) return;
        std::array<char32_t,96> buf;
        S s=normalize(text,buf);
        if (s.size()<3) return;
        Hint h{}; h.at=at;
        if (!extract(s,h)) return;
        h.user=std::hash<std::string_view>{}(uid);
        h.wording=std::hash<S>{}(s);
        hints.push_back(h);
    }

    std::vector<Mark> finish(double duration) {
        std::vector<Mark> marks;
        if (hints.size()<2) return marks;
        std::sort(hints.begin(),hints.end(),[](const Hint& a,const Hint& b){
            return a.target<b.target || (a.target==b.target && a.at<b.at);
        });
        // Only process distinct two-second ranges. Each hint occurs in at most three.
        std::vector<const Hint*> window;
        for (std::size_t b=0;b<hints.size();) {
            int target=hints[b].target;
            window.clear();
            for (auto k=b;k<hints.size() && hints[k].target<=target+2;++k)
                if (duration<=0 || hints[k].target<=duration-2) window.push_back(&hints[k]);
            while (b<hints.size() && hints[b].target==target) ++b;
            std::sort(window.begin(),window.end(),[](auto x,auto y){return x->at<y->at;});
            for (std::size_t a=0;a+1<window.size();++a) {
                const Hint* group[16];
                int times[16];
                int n=0, guides=0, clocks=0, ads=0, variants=0;
                for (auto j=a;j<window.size() && j<a+48 && n<16;++j) {
                    auto h=window[j];
                    if (h->at-window[a]->at>18) break;
                    bool dup=false, same=false;
                    for (int k=0;k<n;++k) {
                        dup |= group[k]->user==h->user;
                        same |= group[k]->wording==h->wording;
                    }
                    if (dup) continue;
                    group[n]=h; times[n++]=h->target;
                    variants+=!same; guides+=h->guide; clocks+=h->clock; ads+=h->ad;
                }
                if (n<2 || (group[0]->at<15 && !(ads && n>=3 && guides>=2))) continue;
                if (variants<2 && guides<3) continue;
                bool strong = guides>=2 || (guides && (ads || clocks)) || (ads && clocks>=2);
                bool weak = n>=3 && (guides || clocks>=2 || ads || variants>=3 || n>=4);
                if (!(strong || weak)) continue;
                // Viewers sometimes post directions several seconds early. Use the
                // upper median of the first six voters so a long tail of late
                // replies cannot delay detection deep into the segment.
                double start=group[0]->at;
                if (n>=4) start=group[(n>=6 ? 6 : n)/2]->at;
                else if (group[1]->at-start>5) start=group[1]->at;
                // For a dispersed cluster protect the preceding spoken sentence.
                if (group[n-1]->at-group[0]->at>=5) start+=1;
                std::sort(times,times+n);
                double end=times[(n-1)/2];
                if (end-start<8) continue;
                if (!marks.empty() && marks.back().end>start) {
                    auto& prev=marks.back();
                    if (n>prev.votes) prev={start,end,n};
                } else marks.push_back({start,end,n});
                break;
            }
        }
        return marks;
    }
};
