package com.vanlinux.katalog;

import org.json.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** A modal foreground LAN session: other catalog editing is paused while listening. */
final class DesktopLanDialog extends JDialog {
    private final DesktopStore store;
    private final Path profilesFile,cache;
    private final Runnable changed;
    private final JPanel content=new JPanel();
    private final JLabel status=new JLabel(" ");
    private LanSync.Host host;
    private int generation;
    private boolean busy;
    private String autoClient;
    private final javax.swing.Timer timer=new javax.swing.Timer(120000,e->{if(!busy&&autoClient!=null)pull(autoClient,true);});
    DesktopLanDialog(JFrame owner,DesktopStore store,Runnable changed)throws Exception{
        super(owner,"Katalog · Red local",true);this.store=store;this.changed=changed;profilesFile=store.dir.resolve("lan-private.json");cache=store.dir.resolve("lan-cache");Files.createDirectories(cache);
        // Recover only this feature's abandoned temporary files, never collection photos.
        try(DirectoryStream<Path> files=Files.newDirectoryStream(cache,"lan-sync-*.katalog")){for(Path f:files)Files.deleteIfExists(f);}
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){if(!busy){stop();timer.stop();dispose();}}});
        setMinimumSize(new Dimension(540,520));setSize(620,640);setLocationRelativeTo(owner);
        JPanel root=new JPanel(new BorderLayout(10,10));root.setBorder(new EmptyBorder(14,14,14,14));content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));root.add(new JScrollPane(content),BorderLayout.CENTER);root.add(status,BorderLayout.SOUTH);setContentPane(root);panel();
    }
    private LanSync.Profiles profiles()throws Exception{return new LanSync.Profiles(Files.exists(profilesFile)?new String(DesktopStore.readLimited(profilesFile,1024*1024),StandardCharsets.UTF_8):"{}");}
    private void save(LanSync.Profiles p)throws Exception{DesktopStore.atomic(profilesFile,p.json().getBytes(StandardCharsets.UTF_8));try{Files.setPosixFilePermissions(profilesFile,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));}catch(UnsupportedOperationException ignored){}}
    private void mark(){try{LanSync.Profiles p=profiles();p.mark();save(p);}catch(Exception e){error(e);}}
    private void stop(){generation++;if(host!=null){host.close();host=null;}}
    private void error(Exception e){status.setText("Intercambio no completado.");JOptionPane.showMessageDialog(this,e.getMessage()==null?"No se pudo completar el intercambio.":e.getMessage(),"Katalog",JOptionPane.ERROR_MESSAGE);}
    private void text(String s){JLabel l=new JLabel("<html>"+escape(s)+"</html>");l.setAlignmentX(Component.LEFT_ALIGNMENT);l.setBorder(new EmptyBorder(4,4,5,4));content.add(l);}
    private static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private void buttons(String[] names,Runnable... actions){JPanel r=new JPanel(new FlowLayout(FlowLayout.LEFT,5,4));r.setAlignmentX(Component.LEFT_ALIGNMENT);for(int i=0;i<names.length;i++){JButton b=new JButton(names[i]);Runnable a=actions[i];b.addActionListener(e->{if(!busy)a.run();});r.add(b);}content.add(r);}
    private void repaintPanel(){content.revalidate();content.repaint();}
    private void panel(){
        stop();timer.stop();content.removeAll();text("Sincronización por red local");
        text("Mantén este panel abierto en ambos dispositivos. Inicia un anfitrión en uno, vincula el otro y sincroniza desde él.");
        try{LanSync.Profiles p=profiles();if(p.last()>0)text("Último intercambio local: "+java.text.DateFormat.getDateTimeInstance().format(new Date(p.last())));
            text("Ofrecer mi catálogo");buttons(new String[]{"+ Autorizar dispositivo"},()->{String n=JOptionPane.showInputDialog(this,"Nombre del dispositivo");if(n!=null)try{LanSync.Profiles pr=profiles();pr.addHost(n);save(pr);hostOptions(n.trim());}catch(Exception e){error(e);}});
            for(String n:p.names(true)){text(n);buttons(new String[]{"Iniciar anfitrión","Revocar"},()->hostOptions(n),()->forget(n,true));}
            text("Conectarme a otro catálogo");buttons(new String[]{"+ Vincular con código"},()->link(null));
            for(String n:p.names(false)){text(n+" · "+p.client(n).endpoint());buttons(new String[]{"Sincronizar ahora",n.equals(autoClient)?"Detener auto":"Auto cada 2 min"},()->{autoClient=null;timer.stop();pull(n,false);},()->{if(n.equals(autoClient)){autoClient=null;panel();}else{autoClient=n;panel();pull(n,true);}});buttons(new String[]{"Actualizar código","Desvincular"},()->link(n),()->forget(n,false));}
            if(autoClient!=null){text("Automático activo: "+autoClient+" · mientras el panel esté abierto; borrados y conflictos requieren revisión.");timer.start();}
        }catch(Exception e){error(e);}
        text("La clave de vinculación es privada. No necesita cuenta, nube ni puertos abiertos hacia Internet.");buttons(new String[]{"Cerrar"},()->{stop();timer.stop();dispose();});repaintPanel();
    }
    private void forget(String n,boolean asHost){
        if(JOptionPane.showConfirmDialog(this,"¿Quitar la autorización guardada? No se eliminará ninguna ficha.","Desvincular",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
        try{LanSync.Profiles p=profiles();p.remove(asHost,n);save(p);if(n.equals(autoClient))autoClient=null;panel();}catch(Exception e){error(e);}
    }
    private void link(String existing){
        JTextField name=new JTextField(existing==null?"":existing,20);if(existing!=null)name.setEditable(false);
        JTextArea code=new JTextArea(3,38);code.setLineWrap(true);code.setWrapStyleWord(true);
        JPanel p=new JPanel(new GridLayout(0,1,4,4));p.add(new JLabel("Nombre del anfitrión"));p.add(name);p.add(new JLabel("Pega el código privado de Katalog"));p.add(new JScrollPane(code));
        if(JOptionPane.showConfirmDialog(this,p,"Vincular",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        try{LanSync.Profiles pr=profiles();pr.saveClient(name.getText(),LanSync.Peer.parse(code.getText()));save(pr);panel();}catch(Exception e){error(e);}
    }
    private void hostOptions(String name){
        try{List<String> ips=LanSync.addresses();if(ips.isEmpty())throw new IOException("No se detectó una IPv4 privada. Conecta a Wi-Fi o Ethernet.");
            JComboBox<String> addr=new JComboBox<>(ips.toArray(new String[0]));JCheckBox auto=new JCheckBox("Aceptar altas y actualizaciones sin conflictos automáticamente");
            JPanel p=new JPanel(new GridLayout(0,1,4,4));p.add(new JLabel("Dirección de red"));p.add(addr);p.add(auto);p.add(new JLabel("Borrados y conflictos siempre requieren revisión."));
            if(JOptionPane.showConfirmDialog(this,p,"Iniciar anfitrión",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)startHost(name,Objects.toString(addr.getSelectedItem()),auto.isSelected());
        }catch(Exception e){error(e);}
    }
    private void startHost(String name,String address,boolean auto){
        stop();timer.stop();autoClient=null;final int g=generation;
        try{LanSync.Peer peer=new LanSync.Peer(address,LanSync.PORT,profiles().hostKey(name));
            host=new LanSync.Host(peer,store.data,cache.toFile(),store::raw,received->SwingUtilities.invokeLater(()->{
                if(g!=generation||!isDisplayable()){received.close();return;}stop();prepare(received,null,name,address,auto);
            }),message->SwingUtilities.invokeLater(()->{if(g==generation)status.setText(message);}));
            content.removeAll();text("Anfitrión activo · "+peer.endpoint());text("Dispositivo autorizado: "+name);
            try{com.google.zxing.common.BitMatrix m=new com.google.zxing.MultiFormatWriter().encode(peer.invite(),com.google.zxing.BarcodeFormat.QR_CODE,250,250);BufferedImage qr=new BufferedImage(250,250,BufferedImage.TYPE_INT_RGB);for(int y=0;y<250;y++)for(int x=0;x<250;x++)qr.setRGB(x,y,m.get(x,y)?0:0xffffff);JLabel label=new JLabel(new ImageIcon(qr));label.setAlignmentX(Component.LEFT_ALIGNMENT);content.add(label);}catch(Exception e){text("QR no disponible. Copia el código.");}
            text("Escanea el QR desde Android o pega el código en otro Katalog de escritorio. No compartas esta clave fuera de tus dispositivos.");
            buttons(new String[]{"Copiar código privado"},()->{Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(peer.invite()),null);status.setText("Código copiado. Compártelo solo con tu dispositivo.");});
            text(auto?"Aceptación automática de cambios seguros. Borrados y conflictos requieren revisión.":"Cada propuesta recibida se revisará antes de guardarla.");
            buttons(new String[]{"Detener anfitrión"},this::panel);status.setText("Esperando conexión…");repaintPanel();host.start();
        }catch(Exception e){stop();error(e);panel();}
    }
    private <T> void work(String label,Callable<T> op,Consumer<T> finished,Consumer<Exception> failed){
        if(busy)return;busy=true;status.setText(label);
        new SwingWorker<T,Void>(){
            protected T doInBackground()throws Exception{return op.call();}
            protected void done(){busy=false;try{finished.accept(get());}catch(Exception e){Throwable c=e.getCause();failed.accept(c instanceof Exception?(Exception)c:e);}}
        }.execute();
    }
    private void pull(String n,boolean auto){
        if(busy)return;
        try{LanSync.Peer peer=profiles().client(n);work("Conectando con "+n+"…",()->LanSync.pull(peer,cache.toFile(),store::raw),r->prepare(r,peer,null,null,auto),e->{if(auto)status.setText("Anfitrión no disponible. Se volverá a intentar.");else error(e);});}catch(Exception e){error(e);}
    }
    private void prepare(LanSync.Received incoming,LanSync.Peer peer,String hostName,String address,boolean auto){
        timer.stop();
        work("Revisando revisiones…",()->new Object[]{LanSync.current(store.data,incoming.manifest.catalog),SyncEngine.plan(store.data,incoming.manifest.catalog)},result->{
            if(Boolean.TRUE.equals(result[0])){incoming.close();mark();status.setText("Catálogos al día.");if(hostName!=null&&auto)startHost(hostName,address,true);else panel();return;}
            SyncEngine.Plan plan=(SyncEngine.Plan)result[1];Map<String,SyncEngine.Choice> choices=new LinkedHashMap<>();
            if(!auto||plan.deletions>0||!plan.conflicts.isEmpty()){
                autoClient=null;
                for(SyncEngine.Conflict c:plan.conflicts){
                    JTextArea comparison=new JTextArea("LOCAL:\n"+describe(c.local)+"\n\nEXTERNA:\n"+describe(c.remote),17,55);comparison.setEditable(false);comparison.setLineWrap(true);comparison.setWrapStyleWord(true);
                    String[] opts=c.canBoth()?new String[]{"Local","Externa","Ambas","Cancelar"}:new String[]{"Local","Externa","Cancelar"};
                    int i=JOptionPane.showOptionDialog(this,new JScrollPane(comparison),"Conflicto: "+c.title(),JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,opts,opts[opts.length-1]);
                    if(i<0||i==opts.length-1){incoming.close();panel();return;}choices.put(c.id,i==0?SyncEngine.Choice.LOCAL:i==1?SyncEngine.Choice.REMOTE:SyncEngine.Choice.BOTH);
                }
                String summary=plan.additions+" nuevas · "+plan.updates+" actualizadas · "+plan.deletions+" eliminadas\n"+incoming.photosTransferred+" fotos transferidas por red · "+plan.conflicts.size()+" conflictos resueltos\n¿Aplicar cambios?";
                if(JOptionPane.showConfirmDialog(this,summary,"Revisar sincronización",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION){incoming.close();panel();return;}
            }
            work("Guardando colección…",()->{
                try{store.importFile(incoming.file.toPath(),incoming.manifest,plan,choices);
                    if(peer!=null){try{LanSync.push(peer,store.data,store::raw);}catch(Exception e){return "Guardado localmente. No se pudo enviar la respuesta; sincroniza de nuevo.";}return "Guardado localmente · propuesta recibida por el anfitrión. Revisa su pantalla.";}
                    return "Sincronización aplicada.";
                }finally{incoming.close();}
            },message->{changed.run();mark();status.setText(message);if(hostName!=null&&auto)startHost(hostName,address,true);else panel();},e->{error(e);panel();});
        },e->{incoming.close();error(e);panel();});
    }
    private static String describe(JSONObject o){return o==null?"Ficha eliminada":o.getJSONObject("fields").toString(2)+"\nFotografías: "+o.getJSONArray("photos");}
}
