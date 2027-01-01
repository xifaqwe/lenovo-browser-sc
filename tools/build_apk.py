from pathlib import Path
import zipfile,zlib,struct,hashlib,os
EMBED=os.environ.get('NO_ENGINE')!='1' and Path('proxy/sing-box-1.12.25-android-arm/sing-box').is_file()
src=Path('orig.apk').read_bytes();z=zipfile.ZipFile('orig.apk')
repl={'classes7.dex':Path('out7.dex').read_bytes(),'AndroidManifest.xml':Path('AndroidManifest.patched.xml').read_bytes()}
newdex=Path('out8.dex').read_bytes()
out=Path('unsigned4.apk').open('wb');cd=[];pos=0
entries=[]
for info in z.infolist():
 name=info.filename
 if name in ['META-INF/MANIFEST.MF','META-INF/SOHUWIRE.SF','META-INF/SOHUWIRE.RSA']:continue
 entries.append((info,name,repl.get(name)))
 if name=='classes7.dex':
  entries.append((None,'classes8.dex',newdex))
def writeraw(info,name,data=None):
 global pos
 flag=info.flag_bits if info else 0x800
 if not any(ord(c)>127 for c in name):flag &= ~0x800
 flags=flag&0x800
 encname=name.encode('utf-8' if flags&0x800 else 'cp437')
 if data is None:
  method=info.compress_type;crc=info.CRC;usize=info.file_size
  if method==0:raw=z.read(name)
  else:
   lo=info.header_offset;nl,el=struct.unpack_from('<HH',src,lo+26);ds=lo+30+nl+el
   raw=src[ds:ds+info.compress_size]
   assert len(raw)==info.compress_size and zlib.crc32(z.read(name))==crc
 else:
  method=0 if name.endswith('.so') else 8
  crc=zlib.crc32(data)&0xffffffff;usize=len(data)
  if method==0:raw=data
  else:
   co=zlib.compressobj(6,zlib.DEFLATED,-15);raw=co.compress(data)+co.flush()
 csize=len(raw);extra=b''
 if method==0:
  alignment=4096 if name.startswith('lib/') and name.endswith('.so') else 4
  need=(-(pos+30+len(encname)))%alignment
  if need:extra=b'\0'*need
 ver=info.extract_version if info else 20
 stamp=info.date_time if info else (2026,12,27,11,0,0)
 dosdate=((stamp[0]-1980)<<9)|(stamp[1]<<5)|stamp[2];dostime=(stamp[3]<<11)|(stamp[4]<<5)|(stamp[5]//2)
 local=struct.pack('<IHHHHHIIIHH',0x04034b50,ver,flags,method,dostime,dosdate,crc,csize,usize,len(encname),len(extra))+encname+extra
 assert out.tell()==pos;out.write(local);dataoff=pos+len(local);assert method!=0 or (pos+30+len(encname)+len(extra))%alignment==0;out.write(raw);pos+=len(local)+csize
 central=struct.pack('<IHHHHHHIIIHHHHHII',0x02014b50,(info.create_version if info else 20)|(info.create_system<<8 if info else 0),ver,flags,method,dostime,dosdate,crc,csize,usize,len(encname),len(extra),0,0,info.internal_attr if info else 0,info.external_attr if info else 0,pos-(len(local)+csize))
 cd.append(central+encname+extra)
for x in entries:writeraw(*x)
for name,data in ([
 ('assets/nodes.json',Path('assets/nodes.json').read_bytes()),
 ('assets/py4.tsv',Path('py4.tsv').read_bytes()),
 ('assets/py4score.tsv',Path('py4score.tsv').read_bytes()),
 ('assets/py4-notices.txt',Path('py4-notices.txt').read_bytes()),
 ('assets/sing-box-LICENSE.txt',Path('assets/sing-box-LICENSE.txt').read_bytes()),
 ('assets/input_hook.js',Path('assets/input_hook.js').read_bytes()),
 ('assets/author_avatar.jpg',Path('assets/author_avatar.jpg').read_bytes()),
] + ([('lib/armeabi/libashproxy.so',Path('proxy/sing-box-1.12.25-android-arm/sing-box').read_bytes())] if EMBED else [])): writeraw(None,name,data)
cdpos=pos;out.write(b''.join(cd));cdsize=len(b''.join(cd))
out.write(struct.pack('<IHHHHIIH',0x06054b50,0,0,len(cd),len(cd),cdsize,cdpos,0));out.close()
a=Path('unsigned4.apk').read_bytes();print(len(a),len(cd),'classes8',len(newdex),'SHA256',hashlib.sha256(a).hexdigest())
zz=zipfile.ZipFile('unsigned4.apk');print('testzip',zz.testzip(),'entries',len(zz.infolist()))
for n in ['classes7.dex','classes8.dex','AndroidManifest.xml','assets/nodes.json','assets/py4.tsv']+(['lib/armeabi/libashproxy.so'] if EMBED else []):
 i=zz.getinfo(n);print(n,i.file_size,i.compress_size,i.compress_type)
print('sig leftovers',[n for n in zz.namelist() if n.startswith('META-INF/')][:8])
