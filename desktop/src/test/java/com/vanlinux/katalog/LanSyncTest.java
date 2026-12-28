package com.vanlinux.katalog;

import org.json.*;
import org.junit.Test;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class LanSyncTest {
    private static int port()throws IOException{try(ServerSocket s=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){return s.getLocalPort();}}
    @Test public void pairingCodesArePrivateAndIndependentlyRevocable()throws Exception{
        LanSync.Profiles p=new LanSync.Profiles("{}");String k=p.addHost("Teléfono"),other=p.addHost("PC");
        assertNotEquals(k,other);
        LanSync.Peer peer=new LanSync.Peer("192.168.1.20",LanSync.PORT,k);assertEquals(k,LanSync.Peer.parse(peer.invite()).secret);
        p.saveClient("PC",peer);p.mark();p=new LanSync.Profiles(p.json());assertEquals(peer.invite(),p.client("PC").invite());assertTrue(p.last()>0);
        p.remove(true,"Teléfono");assertEquals(Collections.singletonList("PC"),p.names(true));
        try{LanSync.Peer.parse("katalog-lan://8.8.8.8:47892/"+k);fail("must reject public address");}catch(IOException expected){}
        try{LanSync.Peer.parse("katalog-lan://192.168.1.20:47892/short");fail("must reject low entropy token length");}catch(IOException expected){}
    }
    @Test(timeout=30000) public void encryptedPullPushAndOnlyMissingPhotos()throws Exception{
        Path dir=Files.createTempDirectory("lan-roundtrip");
        byte[] photo1={1,2,3,4,5},photo2={6,7,8,9};
        try(DesktopStore host=new DesktopStore(dir.resolve("host"));DesktopStore client=new DesktopStore(dir.resolve("client"))){
            JSONObject a=DesktopStore.item("Libros");a.getJSONObject("fields").put("Título","Anfitrión");String id1=host.addPhoto(photo1),id2=host.addPhoto(photo2);a.getJSONArray("photos").put(id1).put(id2);host.save(a);client.addPhoto(photo1);
            JSONObject b=DesktopStore.item("CD");b.getJSONObject("fields").put("Título","Cliente");client.save(b);
            CompletableFuture<LanSync.Received> received=new CompletableFuture<>();LanSync.Peer peer=new LanSync.Peer("127.0.0.1",port(),LanSync.newKey());
            try(LanSync.Host server=new LanSync.Host(peer,host.data,dir.toFile(),host::raw,received::complete,m->received.completeExceptionally(new IOException(m)))){
                server.start();
                try{LanSync.pull(new LanSync.Peer(peer.address,peer.port,LanSync.newKey()),dir.toFile(),client::raw);fail("wrong key accepted");}catch(IOException expected){}
                try(LanSync.Received incoming=LanSync.pull(peer,dir.toFile(),client::raw)){
                    assertEquals(1,incoming.photosTransferred);SyncEngine.Plan plan=SyncEngine.plan(client.data,incoming.manifest.catalog);assertEquals(1,plan.additions);client.importFile(incoming.file.toPath(),incoming.manifest,plan,Map.of());
                }
                assertArrayEquals(photo2,client.raw(id2));
                try(LanSync.Received repeated=LanSync.pull(peer,dir.toFile(),client::raw)){assertEquals(0,repeated.photosTransferred);}
                LanSync.push(peer,client.data,client::raw);
                try(LanSync.Received push=received.get(10,TimeUnit.SECONDS)){assertEquals(0,push.photosTransferred);SyncEngine.Plan plan=SyncEngine.plan(host.data,push.manifest.catalog);assertEquals(1,plan.additions);host.importFile(push.file.toPath(),push.manifest,plan,Map.of());}
                assertEquals(2,host.list().size());assertTrue(LanSync.current(client.data,host.data));
            }
        }
    }
    @Test(timeout=30000) public void conflictsAndDeletionSurviveNetworkRoundTrip()throws Exception{
        Path dir=Files.createTempDirectory("lan-conflicts");
        try(DesktopStore host=new DesktopStore(dir.resolve("host"));DesktopStore client=new DesktopStore(dir.resolve("client"))){
            JSONObject a=DesktopStore.item("Libros");a.getJSONObject("fields").put("Título","Original");host.save(a);
            JSONObject merged=SyncEngine.plan(client.data,host.data).resolve(Map.of(),client.device);client.commit(merged);
            JSONObject h=SyncEngine.copy(host.list().get(0));h.getJSONObject("fields").put("Título","Edición anfitrión");host.save(h);client.delete(a.getString("id"));
            CompletableFuture<LanSync.Received> received=new CompletableFuture<>();
            LanSync.Peer peer=new LanSync.Peer("127.0.0.1",port(),LanSync.newKey());
            try(LanSync.Host server=new LanSync.Host(peer,host.data,dir.toFile(),host::raw,received::complete,m->received.completeExceptionally(new IOException(m)))){
                server.start();
                try(LanSync.Received r=LanSync.pull(peer,dir.toFile(),client::raw)){
                    SyncEngine.Plan plan=SyncEngine.plan(client.data,r.manifest.catalog);assertEquals(1,plan.conflicts.size());assertFalse(plan.conflicts.get(0).canBoth());client.importFile(r.file.toPath(),r.manifest,plan,Map.of(a.getString("id"),SyncEngine.Choice.LOCAL));
                }
                LanSync.push(peer,client.data,client::raw);
                try(LanSync.Received r=received.get(10,TimeUnit.SECONDS)){SyncEngine.Plan plan=SyncEngine.plan(host.data,r.manifest.catalog);assertEquals(1,plan.deletions);assertEquals(0,plan.conflicts.size());host.importFile(r.file.toPath(),r.manifest,plan,Map.of());}
                assertEquals(0,host.list().size());assertTrue(LanSync.current(host.data,client.data));
            }
        }
    }
}
