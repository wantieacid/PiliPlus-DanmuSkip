import zipfile,sys
src,dst=sys.argv[1:]
with zipfile.ZipFile(src) as z,zipfile.ZipFile(dst,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=6) as out:
    assert z.testzip() is None
    for info in z.infolist():
        name=info.filename
        if name.startswith('lib/') and not name.startswith('lib/arm64-v8a/'):continue
        if name.startswith('META-INF/') and (name.endswith(('.RSA','.SF','.DSA','.EC')) or name=='META-INF/MANIFEST.MF'):continue
        data=z.read(info)
        info.extra=b''
        out.writestr(info,data)
