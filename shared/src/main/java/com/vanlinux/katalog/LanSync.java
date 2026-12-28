package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.crypto.*;
import javax.crypto.spec.*;

/**
 * Katalog LAN v1. An out-of-band 256-bit random pairing key authenticates both
 * peers. Fresh nonces derive independent directional keys for AES-GCM records.
 * No catalogue or credential is sent in plaintext. No public network discovery.
 */
public final class LanSync {
    public static final int PORT=47892;
    private static final int MAGIC=0x4b4c4e31, MAX_FRAME=PortableArchive.MAX_MANIFEST, TIMEOUT=90000;
    private static final SecureRandom RANDOM=new SecureRandom();
    private LanSync(){}
    public static String newKey(){return Base64.getUrlEncoder().withoutPadding().encodeToString(random(32));}
    private static byte[] random(int n){byte[] b=new byte[n];RANDOM.nextBytes(b);return b;}
    private static byte[] key(String s)throws IOException{
        try{byte[] b=Base64.getUrlDecoder().decode(s);if(b.length!=32||!s.matches("[A-Za-z0-9_-]{43}")||!Base64.getUrlEncoder().withoutPadding().encodeToString(b).equals(s))throw new IllegalArgumentException();return b;}
        catch(IllegalArgumentException e){throw new IOException("Clave de vinculación inválida");}
    }
    public static boolean privateAddress(String text){
        if(text==null||!text.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        try{String[] p=text.split("\\.");int[] n=new int[4];for(int i=0;i<4;i++){n[i]=Integer.parseInt(p[i]);if(n[i]>255||!Integer.toString(n[i]).equals(p[i]))return false;}
            return n[0]==10||n[0]==172&&n[1]>=16&&n[1]<=31||n[0]==192&&n[1]==168||n[0]==169&&n[1]==254||n[0]==127;
        }catch(Exception e){return false;}
    }
    public static List<String> addresses()throws SocketException{
        List<String> out=new ArrayList<>();Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();if(all==null)return out;
        while(all.hasMoreElements()){NetworkInterface n=all.nextElement();if(!n.isUp()||n.isLoopback())continue;Enumeration<InetAddress> ips=n.getInetAddresses();while(ips.hasMoreElements()){InetAddress ip=ips.nextElement();String a=ip.getHostAddress();if(ip instanceof Inet4Address&&privateAddress(a)&&!a.startsWith("127."))out.add(a);}}
        Collections.sort(out);return out;
    }
    public static final class Peer {
        public final String address,secret;public final int port;
        public Peer(String address,int port,String secret)throws IOException{if(!privateAddress(address)||port<1024||port>65535)throw new IOException("Se requiere una dirección IPv4 privada y puerto válido");key(secret);this.address=address;this.port=port;this.secret=secret;}
        public String invite(){return "katalog-lan://"+address+":"+port+"/"+secret;}
        public String endpoint(){return address+":"+port;}
        public static Peer parse(String input)throws IOException{
            String s=input.trim();if(!s.matches("katalog-lan://[0-9.]+:[0-9]{1,5}/[A-Za-z0-9_-]{43}"))throw new IOException("Código de vinculación no válido");
            int i=s.indexOf(':',14),j=s.indexOf('/',i);try{return new Peer(s.substring(14,i),Integer.parseInt(s.substring(i+1,j)),s.substring(j+1));}catch(IndexOutOfBoundsException|NumberFormatException e){throw new IOException("Código de vinculación no válido");}
        }
    }
    // Each host profile has a separately revocable random key; each client saves
    // the invitation in its own private application storage.
    public static final class Profiles {
        private final JSONObject root;
        public Profiles(String json)throws JSONException{root=new JSONObject(json==null?"{}":json);if(!root.has("host"))root.put("host",new JSONObject());if(!root.has("client"))root.put("client",new JSONObject());root.getJSONObject("host");root.getJSONObject("client");}
        public List<String> names(boolean host)throws JSONException{List<String> out=new ArrayList<>();root.getJSONObject(host?"host":"client").keys().forEachRemaining(out::add);Collections.sort(out);return out;}
        private static String name(String s)throws IOException{String n=s.trim();if(n.isEmpty()||n.length()>80)throw new IOException("Escribe un nombre de dispositivo (1–80 caracteres)");return n;}
        public String hostKey(String label)throws Exception{return root.getJSONObject("host").getString(name(label));}
        public String addHost(String label)throws Exception{String n=name(label);JSONObject h=root.getJSONObject("host");if(h.has(n))throw new IOException("Ya existe ese dispositivo");String k=newKey();h.put(n,k);return k;}
        public void saveClient(String label,Peer p)throws Exception{root.getJSONObject("client").put(name(label),p.invite());}
        public Peer client(String label)throws Exception{return Peer.parse(root.getJSONObject("client").getString(name(label)));}
        public void remove(boolean host,String label)throws Exception{root.getJSONObject(host?"host":"client").remove(name(label));}
        public long last() {return root.optLong("last",0);}
        public void mark()throws JSONException{root.put("last",System.currentTimeMillis());}
        public String json(){return root.toString();}
    }
    // Compare revisions and schema membership, not presentation order or local
    // rule values that intentionally prevail on each device.
    public static boolean current(JSONObject a,JSONObject b)throws Exception{
        if(!same(SyncEngine.entries(a),SyncEngine.entries(b)))return false;
        return membership(a.getJSONObject("categories"),false).equals(membership(b.getJSONObject("categories"),false))
            &&membership(a.optJSONObject("categoryRules"),true).equals(membership(b.optJSONObject("categoryRules"),true));
    }
    private static Map<String,Set<String>> membership(JSONObject obj,boolean rules)throws JSONException{
        Map<String,Set<String>> out=new TreeMap<>();if(obj==null)return out;Iterator<String> keys=obj.keys();
        while(keys.hasNext()){String k=keys.next();Set<String> fields=new TreeSet<>();if(rules){obj.getJSONObject(k).keys().forEachRemaining(fields::add);}else{JSONArray arr=obj.getJSONArray(k);for(int i=0;i<arr.length();i++)fields.add(arr.getString(i));}if(!rules||!fields.isEmpty())out.put(k,fields);}return out;
    }
    private static boolean same(Object a,Object b)throws JSONException{
        if(a instanceof JSONObject&&b instanceof JSONObject){JSONObject x=(JSONObject)a,y=(JSONObject)b;if(x.length()!=y.length())return false;Iterator<String> k=x.keys();while(k.hasNext()){String key=k.next();if(!y.has(key)||!same(x.get(key),y.get(key)))return false;}return true;}
        if(a instanceof Number&&b instanceof Number)return a.toString().equals(b.toString());
        return Objects.equals(a,b);
    }
    private static byte[] mac(byte[] key,String label,byte[] client,byte[] server)throws Exception{
        Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));m.update(("Katalog-LAN-v1/"+label).getBytes(StandardCharsets.US_ASCII));m.update(client);m.update(server);return m.doFinal();
    }
    private static byte[] exact(DataInputStream in,int len)throws IOException{byte[] b=new byte[len];in.readFully(b);return b;}
    private static final class Channel implements AutoCloseable{
        final Socket socket;final DataInputStream in;final DataOutputStream out;final byte[] sendKey,receiveKey;
        long sent,received;
        Channel(Socket socket,byte[] secret,boolean server)throws Exception{
            this.socket=socket;socket.setSoTimeout(8000);in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            byte[] c,s;
            if(server){
                if(in.readInt()!=MAGIC)throw new IOException("Protocolo desconocido");c=exact(in,32);s=random(32);out.write(s);out.write(mac(secret,"server-auth",c,s));out.flush();
                if(!MessageDigest.isEqual(exact(in,32),mac(secret,"client-auth",c,s)))throw new IOException("Dispositivo no autorizado");
            }else{
                c=random(32);out.writeInt(MAGIC);out.write(c);out.flush();s=exact(in,32);
                if(!MessageDigest.isEqual(exact(in,32),mac(secret,"server-auth",c,s)))throw new IOException("El anfitrión no coincide con la clave guardada");
                out.write(mac(secret,"client-auth",c,s));out.flush();
            }
            sendKey=mac(secret,server?"server-to-client":"client-to-server",c,s);receiveKey=mac(secret,server?"client-to-server":"server-to-client",c,s);socket.setSoTimeout(TIMEOUT);
        }
        private static byte[] crypt(int mode,byte[] k,long index,int length,byte[] payload)throws Exception{
            if(index<0)throw new IOException("Sesión agotada");byte[] nonce=ByteBuffer.allocate(12).putInt(0).putLong(index).array();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(mode,new SecretKeySpec(k,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(ByteBuffer.allocate(12).putLong(index).putInt(length).array());return cipher.doFinal(payload);
        }
        void send(byte[] b)throws Exception{if(b.length>MAX_FRAME)throw new IOException("Mensaje demasiado grande");byte[] enc=crypt(Cipher.ENCRYPT_MODE,sendKey,sent++,b.length,b);out.writeInt(enc.length);out.write(enc);out.flush();}
        byte[] receive(int max)throws Exception{int len=in.readInt();if(len<16||len>max+16)throw new IOException("Tamaño de mensaje inválido");return crypt(Cipher.DECRYPT_MODE,receiveKey,received++,len-16,exact(in,len));}
        void text(String text)throws Exception{send(text.getBytes(StandardCharsets.UTF_8));}
        String text(int max)throws Exception{return new String(receive(max),StandardCharsets.UTF_8);}
        @Override public void close()throws IOException{socket.close();}
    }
    private static Channel connect(Peer p)throws Exception{
        Socket s=new Socket();try{s.connect(new InetSocketAddress(p.address,p.port),5000);return new Channel(s,key(p.secret),false);}catch(Exception e){s.close();throw e;}
    }
    private static JSONObject catalogue(Channel c)throws Exception{
        JSONObject data=new JSONObject(c.text(MAX_FRAME));if(!data.has("sync"))throw new IOException("El catálogo no contiene revisiones");PortableArchive.references(data);return data;
    }
    private static byte[] validPhoto(String id,PortableArchive.Source source)throws Exception{
        byte[] b=source.read(id);if(b==null||b.length==0||b.length>PortableArchive.MAX_IMAGE||!id.equals(SyncEngine.sha(b)))throw new IOException("Fotografía inválida: "+id);return b;
    }
    private static boolean has(String id,PortableArchive.Source source){try{validPhoto(id,source);return true;}catch(Exception e){return false;}}
    public static final class Received implements AutoCloseable{
        public final File file;public final PortableArchive.Manifest manifest;public final int photosTransferred;
        Received(File f,PortableArchive.Manifest m,int count){file=f;manifest=m;photosTransferred=count;}
        @Override public void close(){file.delete();}
    }
    private static void sendSnapshot(Channel c,JSONObject data,PortableArchive.Source source)throws Exception{
        Set<String> refs=PortableArchive.references(data);c.text(data.toString());JSONArray want=new JSONArray(c.text(8*1024*1024));Set<String> seen=new HashSet<>();long total=0;
        if(want.length()>refs.size())throw new IOException("Solicitud de fotografías inválida");
        for(int i=0;i<want.length();i++){
            String id=want.getString(i);if(!refs.contains(id)||!seen.add(id))throw new IOException("Fotografía no autorizada");
            byte[] bytes=validPhoto(id,source);total+=bytes.length;if(total>PortableArchive.MAX_PAYLOAD)throw new IOException("Transferencia demasiado grande");c.send(bytes);
        }
        if(!"RECEIVED".equals(c.text(100)))throw new IOException("El receptor no confirmó el archivo");
    }
    private static Received receiveSnapshot(Channel c,File cache,PortableArchive.Source local)throws Exception{
        JSONObject data=catalogue(c);Set<String> refs=PortableArchive.references(data),missing=new LinkedHashSet<>();
        for(String id:refs)if(!has(id,local))missing.add(id);
        c.text(new JSONArray(missing).toString());
        File file=File.createTempFile("lan-sync-", ".katalog",cache);boolean good=false;
        try{
            // Both directions request only missing SHA-256 images. The local ZIP
            // is assembled in reference order, then ordinary archive review is reused.
            try(OutputStream out=new FileOutputStream(file)){
                PortableArchive.write(data,out,id->missing.contains(id)?c.receive(PortableArchive.MAX_IMAGE):validPhoto(id,local));
            }
            PortableArchive.Manifest manifest;try(InputStream in=new FileInputStream(file)){manifest=PortableArchive.inspect(in);}
            c.text("RECEIVED");good=true;return new Received(file,manifest,missing.size());
        }finally{if(!good)file.delete();}
    }
    public static Received pull(Peer peer,File cache,PortableArchive.Source local)throws Exception{
        try(Channel c=connect(peer)){c.text("PULL");return receiveSnapshot(c,cache,local);}
    }
    public static void push(Peer peer,JSONObject data,PortableArchive.Source source)throws Exception{
        try(Channel c=connect(peer)){c.text("PUSH");sendSnapshot(c,data,source);}
    }
    public static final class Host implements AutoCloseable{
        private final ServerSocket server;private final Peer peer;private final byte[] secret;
        private final JSONObject data;private final File cache;private final PortableArchive.Source source;
        private final Consumer<Received> onReceived;private final Consumer<String> onError;
        private final AtomicBoolean closed=new AtomicBoolean();private volatile Socket active;
        public Host(Peer invite,JSONObject data,File cache,PortableArchive.Source source,Consumer<Received> received,Consumer<String> error)throws Exception{
            this.peer=invite;this.secret=key(invite.secret);this.data=SyncEngine.copy(data);PortableArchive.references(this.data);this.cache=cache;this.source=source;this.onReceived=received;this.onError=error;
            server=new ServerSocket();try{server.setReuseAddress(true);server.bind(new InetSocketAddress(invite.address,invite.port),4);}catch(Exception e){server.close();throw e;}
        }
        private final AtomicBoolean started=new AtomicBoolean();
        public void start(){if(closed.get()||!started.compareAndSet(false,true))return;Thread t=new Thread(this::run,"katalog-lan-host");t.setDaemon(true);t.start();}
        public String endpoint(){return peer.endpoint();}
        private void run(){
            while(!closed.get()){
                boolean authenticated=false;Received incoming=null;
                try(Socket socket=server.accept()){
                    active=socket;if(closed.get())return;
                    if(!(socket.getInetAddress() instanceof Inet4Address)||!privateAddress(socket.getInetAddress().getHostAddress()))continue;
                    try(Channel c=new Channel(socket,secret,true)){
                        authenticated=true;String cmd=c.text(16);
                        if("PULL".equals(cmd))sendSnapshot(c,data,source);
                        else if("PUSH".equals(cmd))incoming=receiveSnapshot(c,cache,source);
                        else throw new IOException("Operación no reconocida");
                    }
                    if(incoming!=null){
                        // One pending review at a time. Close listener before handing
                        // the package to UI so editing cannot race additional writes.
                        if(closed.get()){incoming.close();return;}close();onReceived.accept(incoming);return;
                    }
                }catch(Exception e){if(incoming!=null)incoming.close();if(!closed.get()&&authenticated)onError.accept("Intercambio interrumpido: "+(e.getMessage()==null?"error de conexión":e.getMessage()));}
                finally{active=null;}
            }
        }
        @Override public void close(){if(!closed.compareAndSet(false,true))return;try{server.close();}catch(IOException ignored){}Socket s=active;if(s!=null)try{s.close();}catch(IOException ignored){}}
    }
}
