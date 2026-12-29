# Windows PowerShell 5.1 or PowerShell 7. No external modules.
# Frame layout per hive_ce/lib/src/binary/{frame,binary_writer_impl}.dart.
[CmdletBinding()]
param(
    [ValidateSet('Status','Install','Restore')]
    [string] $Action = 'Status',
    [string] $HivePath = (Join-Path $env:APPDATA 'com.example\piliplus\hive\setting.hive'),
    [ValidateRange(1,64)] [int] $CategoryCount = 12
)
$ErrorActionPreference = 'Stop'
$HivePath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($HivePath)
if ([IO.Path]::GetFileName($HivePath) -ine 'setting.hive') { throw 'Expected a PiliPlus setting.hive file.' }
if (-not [IO.File]::Exists($HivePath)) { throw "Settings not found: $HivePath" }
if (-not ('PiliDmSettings' -as [type])) {
Add-Type -Language CSharp -TypeDefinition @"
using System;
using System.IO;
using System.Text;
using System.Diagnostics;
using System.Collections.Generic;

public static class PiliDmSettings {
    const string Url = "http://127.0.0.1:38765";
    static readonly string[] Keys = {"enableSponsorBlock","blockServer","blockTrack","blockSettings"};
    static readonly Encoding Utf8 = new UTF8Encoding(false, true);

    static uint Crc(byte[] data, int offset, int count) {
        uint c=0xffffffff;
        for (int i=offset; i<offset+count; ++i) {
            c ^= data[i];
            for (int b=0;b<8;++b) c = (c>>1) ^ ((c & 1)==0 ? 0u : 0xedb88320u);
        }
        return ~c;
    }
    // Keep original encoded values, including tombstones. Ignore unrelated values.
    static Dictionary<string,byte[]> Read(byte[] data) {
        var d = new Dictionary<string,byte[]>(StringComparer.Ordinal);
        foreach (string key in Keys) d[key]=new byte[0];
        int i=0;
        while (i<data.Length) {
            if (data.Length-i<10) throw new InvalidDataException("Truncated Hive frame at "+i);
            int n=BitConverter.ToInt32(data,i);
            if (n<10 || n>data.Length-i || Crc(data,i,n-4)!=BitConverter.ToUInt32(data,i+n-4))
                throw new InvalidDataException("Hive length or CRC mismatch at "+i);
            int stop=i+n-4;
            if (data[i+4]==1) {
                int k=data[i+5], p=i+6+k;
                if (p>stop) throw new InvalidDataException("Bad Hive key at "+i);
                string key=Utf8.GetString(data,i+6,k);
                if (d.ContainsKey(key)) {
                    d[key]=new byte[stop-p];
                    Buffer.BlockCopy(data,p,d[key],0,stop-p);
                }
            } else if (data[i+4]!=0 || n<13) throw new InvalidDataException("Bad Hive key type at "+i);
            i+=n;
        }
        return d;
    }
    static Dictionary<string,byte[]> Desired(int count) {
        var d=new Dictionary<string,byte[]>();
        d[Keys[0]]=new byte[]{3,1};
        d[Keys[2]]=new byte[]{3,0};
        using (var stream=new MemoryStream())
        using (var w=new BinaryWriter(stream)) {
            byte[] url=Utf8.GetBytes(Url);
            w.Write((byte)4); w.Write(url.Length); w.Write(url);
            d[Keys[1]]=stream.ToArray();
            stream.SetLength(0);
            // Hive List<int>: each item is a little-endian Float64.
            w.Write((byte)6); w.Write(count);
            for (int i=0;i<count;++i) w.Write(i==0 ? 1.0 : 4.0);
            d[Keys[3]]=stream.ToArray();
        }
        return d;
    }
    static bool Same(byte[] a, byte[] b) {
        if (a.Length!=b.Length) return false;
        for (int i=0;i<a.Length;++i) if (a[i]!=b[i]) return false;
        return true;
    }
    static bool Matches(Dictionary<string,byte[]> a,Dictionary<string,byte[]> b) {
        foreach (string k in Keys) if (!Same(a[k],b[k])) return false;
        return true;
    }
    static byte[] Update(byte[] original, Dictionary<string,byte[]> cur, Dictionary<string,byte[]> target) {
        using(var stream=new MemoryStream())
        using(var w=new BinaryWriter(stream)) {
            w.Write(original);
            foreach (string key in Keys) {
                if (Same(cur[key],target[key])) continue;
                byte[] k=Utf8.GetBytes(key), v=target[key];
                int start=(int)stream.Position, n=10+k.Length+v.Length;
                w.Write(n); w.Write((byte)1); w.Write((byte)k.Length); w.Write(k); w.Write(v);
                w.Write(Crc(stream.GetBuffer(),start,n-4));
            }
            return stream.ToArray();
        }
    }
    static void RequireClosed() {
        if (Process.GetProcessesByName("piliplus").Length!=0 || Process.GetProcessesByName("PiliPlus.Original").Length!=0)
            throw new IOException("Please exit PiliPlus completely, including the system tray.");
    }
    static byte[] Load(string path) {
        if ((File.GetAttributes(path) & FileAttributes.ReparsePoint)!=0)
            throw new IOException("Refusing a linked settings or backup file.");
        if (new FileInfo(path).Length>64L*1024*1024) throw new IOException("Unexpected settings file size.");
        return File.ReadAllBytes(path);
    }
    static void SaveNew(string path,byte[] data) {
        using (var fs=new FileStream(path,FileMode.CreateNew,FileAccess.Write,FileShare.None)) {
            fs.Write(data,0,data.Length);
            fs.Flush(true);
        }
    }
    static void WriteChecked(string path,byte[] data) {
        string tmp=path+"."+Guid.NewGuid().ToString("N")+".tmp";
        try {
            SaveNew(tmp,data);
            if (!Same(Load(tmp),data)) throw new IOException("Backup read-back failed.");
            File.Move(tmp,path);
        } finally { if (File.Exists(tmp)) File.Delete(tmp); }
    }
    static string Show(byte[] v) {
        if (v.Length==0) return "default";
        if (v.Length==2 && v[0]==3) return (v[1]!=0).ToString();
        if (v[0]==4) return Same(v,Desired(1)[Keys[1]]) ? Url : "custom";
        if (v[0]==6 && v.Length>=5) {
            int n=BitConverter.ToInt32(v,1);
            if (n>=0 && n<=64 && v.Length==5+n*8) {
                var result=new List<string>();
                for(int i=0;i<n;++i) result.Add(BitConverter.ToDouble(v,5+i*8).ToString());
                return "["+String.Join(",",result)+"]";
            }
        }
        return "custom";
    }
    public static string Run(string path,string action,int count) {
        string backup=path+".pili-dm-original.bak";
        var desired=Desired(count);
        if (action=="status") {
            var current=Read(Load(path));
            var report=new StringBuilder();
            report.AppendLine("CRC=OK");
            foreach (string key in Keys) report.AppendLine(key+"="+Show(current[key]));
            report.AppendLine("Configured="+Matches(current,desired));
            report.Append("RestorePoint="+File.Exists(backup));
            return report.ToString();
        }
        RequireClosed();
        string lockPath=Path.ChangeExtension(path,".lock");
        if (File.Exists(path+"c")) throw new IOException("Hive compaction pending. Open and exit PiliPlus before retrying.");
        bool existed=File.Exists(lockPath);
        var lockOpts=existed ? FileOptions.None : FileOptions.DeleteOnClose;
        using(var guard=new FileStream(lockPath,existed ? FileMode.Open : FileMode.CreateNew,FileAccess.ReadWrite,FileShare.None,4096,lockOpts)) {
            guard.Lock(0,1);
            RequireClosed();
            var original=Load(path);
            var cur=Read(original);
            bool restore=action=="restore";
            if (restore && !File.Exists(backup)) throw new IOException("No active restore point: "+backup);
            var target=restore ? Read(Load(backup)) : desired;
            if (!restore && File.Exists(backup)) Read(Load(backup));
            if (!restore && Matches(cur,target)) return "Already configured.";
            string stamp=DateTime.UtcNow.ToString("yyyyMMdd-HHmmss-fffffff");
            if (!Matches(cur,target)) {
                var updated=Update(original,cur,target);
                if (!Matches(Read(updated),target)) throw new IOException("Hive validation failed.");
                string prior=(!restore && !File.Exists(backup)) ? backup : path+".pili-dm-before-"+stamp+".bak";
                WriteChecked(prior,original);
                string tmp=path+"."+Guid.NewGuid().ToString("N")+".tmp";
                try {
                    SaveNew(tmp,updated);
                    if (!Same(Load(tmp),updated)) throw new IOException("Staged read-back failed.");
                    RequireClosed();
                    using (var probe=File.Open(path,FileMode.Open,FileAccess.Read,FileShare.None)) {
                        if (probe.Length!=original.Length) throw new IOException("Hive changed during setup.");
                        using (var reader=new BinaryReader(probe)) {
                            if (!Same(reader.ReadBytes(original.Length),original)) throw new IOException("Hive changed during setup.");
                        }
                    }
                    File.Replace(tmp,path,null);
                    if (!Matches(Read(Load(path)),target)) throw new IOException("Final check failed. Backup: "+prior);
                } finally { if (File.Exists(tmp)) File.Delete(tmp); }
            }
            if (restore) {
                File.Move(backup,backup+"."+stamp);
                return "Restored four sponsor settings. Other settings preserved.";
            }
            return "Installed. Restore point: "+backup;
        }
    }
}
"@
}
[PiliDmSettings]::Run($HivePath,$Action.ToLowerInvariant(),$CategoryCount)

