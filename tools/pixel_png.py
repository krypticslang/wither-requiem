import zlib, struct
def read(path):
    d=open(path,'rb').read(); pos=8; idat=b''; w=h=0
    while pos<len(d):
        n,t=struct.unpack('>I4s',d[pos:pos+8]); body=d[pos+8:pos+8+n]; pos+=12+n
        if t==b'IHDR': w,h=struct.unpack('>II',body[:8])
        elif t==b'IDAT': idat+=body
    raw=zlib.decompress(idat); bpp=4; stride=w*bpp; out=[]; prev=bytearray(stride); p=0
    for _ in range(h):
        f=raw[p]; line=bytearray(raw[p+1:p+1+stride]); p+=1+stride
        for i in range(stride):
            a=line[i-bpp] if i>=bpp else 0; b=prev[i]; c=prev[i-bpp] if i>=bpp else 0
            if f==1: line[i]=(line[i]+a)&255
            elif f==2: line[i]=(line[i]+b)&255
            elif f==3: line[i]=(line[i]+((a+b)>>1))&255
            elif f==4:
                pa=abs(b-c); pb=abs(a-c); pc=abs(a+b-2*c)
                pr=a if pa<=pb and pa<=pc else (b if pb<=pc else c); line[i]=(line[i]+pr)&255
        out.append([tuple(line[x*4:x*4+4]) for x in range(w)]); prev=line
    return w,h,out
def write(path,w,h,px):
    raw=b''.join(b'\x00'+b''.join(bytes(px[y][x]) for x in range(w)) for y in range(h))
    def ch(t,b): return struct.pack('>I',len(b))+t+b+struct.pack('>I',zlib.crc32(t+b)&0xffffffff)
    open(path,'wb').write(b'\x89PNG\r\n\x1a\n'+ch(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))+ch(b'IDAT',zlib.compress(raw,9))+ch(b'IEND',b''))
