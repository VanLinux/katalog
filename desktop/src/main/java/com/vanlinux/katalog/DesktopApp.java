package com.vanlinux.katalog;

import org.json.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import javax.swing.event.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Katalog desktop: portable catalog, accessible Swing controls and Gruvbox colors. */
public final class DesktopApp extends JFrame {
    private static final Color BG=new Color(0x282828),PANEL=new Color(0x3c3836),LINE=new Color(0x504945),INK=new Color(0xebdbb2),MUTED=new Color(0xbdae93),GREEN=new Color(0xb8bb26),YELLOW=new Color(0xfabd2f);
    private final DesktopStore store;
    private final JTextField search=new JTextField();
    private final JComboBox<String> categories=new JComboBox<>(),states=new JComboBox<>();
    private final JLabel count=new JLabel(),title=new JLabel("Selecciona una ficha"),subtitle=new JLabel(" "),cover=new JLabel("Sin carátula",SwingConstants.CENTER);
    private final JTextArea detail=new JTextArea();
    private final JTable table;
    private final DefaultTableModel listModel=new DefaultTableModel(new Object[]{"Título","Categoría","Autor / artista","Estado","Año"},0){public boolean isCellEditable(int r,int c){return false;}};
    private List<JSONObject> visible=new ArrayList<>();private boolean refreshing;
    public static void main(String[] args){SwingUtilities.invokeLater(()->{try{theme();DesktopStore s=new DesktopStore(DesktopStore.location());new DesktopApp(s).setVisible(true);}catch(Exception e){JOptionPane.showMessageDialog(null,e.getMessage(),"Katalog no pudo abrir",JOptionPane.ERROR_MESSAGE);}});}
    private static void theme(){
        try{UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());}catch(Exception ignored){}
        for(String k:List.of("Panel.background","OptionPane.background","MenuBar.background","ScrollPane.background","Viewport.background","TabbedPane.background"))UIManager.put(k,BG);
        for(String k:List.of("Button.background","TextField.background","TextArea.background","ComboBox.background","List.background","Table.background","TableHeader.background","MenuItem.background"))UIManager.put(k,PANEL);
        for(String k:List.of("Label.foreground","Button.foreground","TextField.foreground","TextArea.foreground","ComboBox.foreground","List.foreground","Table.foreground","TableHeader.foreground","MenuItem.foreground","OptionPane.messageForeground"))UIManager.put(k,INK);
        UIManager.put("TextField.caretForeground",INK);UIManager.put("TextArea.caretForeground",INK);UIManager.put("Table.selectionBackground",new Color(0x665c54));UIManager.put("Table.selectionForeground",INK);UIManager.put("List.selectionBackground",LINE);UIManager.put("List.selectionForeground",INK);UIManager.put("Table.gridColor",LINE);UIManager.put("Button.focus",YELLOW);
    }
    private DesktopApp(DesktopStore store)throws Exception{
        super("Katalog "+DesktopUpdates.VERSION);this.store=store;setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);setMinimumSize(new Dimension(850,570));setSize(1180,760);setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){try{store.close();}catch(Exception ignored){}dispose();}});
        JPanel root=new JPanel(new BorderLayout(14,14));root.setBorder(new EmptyBorder(18,20,16,20));setContentPane(root);
        JPanel header=new JPanel(new BorderLayout(15,6));JLabel brand=new JLabel("katalog");brand.setForeground(GREEN);brand.setFont(brand.getFont().deriveFont(Font.BOLD,31f));header.add(brand,BorderLayout.WEST);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,7,0));actions.add(button("+ Nueva ficha",this::create,true));actions.add(button("Nueva categoría",this::newCategory,false));actions.add(button("Exportar .katalog",this::export,false));actions.add(button("Sincronizar archivo",this::importFile,false));actions.add(button("Red local",this::lan,true));header.add(actions,BorderLayout.EAST);root.add(header,BorderLayout.NORTH);
        JPanel left=new JPanel(new BorderLayout(0,9)),filters=new JPanel(new GridBagLayout());GridBagConstraints gc=new GridBagConstraints();gc.insets=new Insets(2,2,2,2);gc.fill=GridBagConstraints.HORIZONTAL;
        gc.gridx=0;gc.gridy=0;gc.weightx=1;JPanel q=new JPanel(new BorderLayout(5,3));q.add(new JLabel("Buscar"),BorderLayout.NORTH);q.add(search);filters.add(q,gc);gc.gridx=1;gc.weightx=0.35;JPanel c=new JPanel(new BorderLayout(5,3));c.add(new JLabel("Categoría"),BorderLayout.NORTH);c.add(categories);filters.add(c,gc);gc.gridx=2;JPanel st=new JPanel(new BorderLayout(5,3));st.add(new JLabel("Estado"),BorderLayout.NORTH);st.add(states);filters.add(st,gc);
        search.setToolTipText("Título, autor, ISBN, etiqueta o campo personalizado");search.getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){refreshList();}public void removeUpdate(DocumentEvent e){refreshList();}public void changedUpdate(DocumentEvent e){refreshList();}});
        categories.addActionListener(e->refreshList());states.addActionListener(e->refreshList());left.add(filters,BorderLayout.NORTH);
        table=new JTable(listModel);table.setRowHeight(34);table.setFillsViewportHeight(true);table.setAutoCreateRowSorter(true);table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);table.getColumnModel().getColumn(0).setPreferredWidth(220);table.getColumnModel().getColumn(2).setPreferredWidth(130);table.getSelectionModel().addListSelectionListener(e->{if(!e.getValueIsAdjusting())showSelected();});table.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){if(e.getClickCount()==2)editSelected();}});
        JScrollPane tableScroll=new JScrollPane(table);tableScroll.setBorder(new LineBorder(LINE));left.add(tableScroll,BorderLayout.CENTER);
        JPanel lower=new JPanel(new BorderLayout());count.setForeground(MUTED);lower.add(count,BorderLayout.WEST);lower.add(button("CSV de inventario",this::csv,false),BorderLayout.EAST);left.add(lower,BorderLayout.SOUTH);
        JPanel right=new JPanel(new BorderLayout(0,10));right.setBorder(new EmptyBorder(0,9,0,0));JPanel heading=new JPanel(new GridLayout(2,1,0,3));title.setFont(title.getFont().deriveFont(Font.BOLD,20f));subtitle.setForeground(MUTED);heading.add(title);heading.add(subtitle);right.add(heading,BorderLayout.NORTH);
        JPanel body=new JPanel(new BorderLayout(0,10));cover.setPreferredSize(new Dimension(280,245));cover.setOpaque(true);cover.setBackground(PANEL);cover.setForeground(MUTED);body.add(cover,BorderLayout.NORTH);
        detail.setEditable(false);detail.setLineWrap(true);detail.setWrapStyleWord(true);detail.setBackground(BG);detail.setBorder(new EmptyBorder(6,4,6,4));JScrollPane ds=new JScrollPane(detail);ds.setBorder(new LineBorder(LINE));body.add(ds);right.add(body);
        JPanel edit=new JPanel(new GridLayout(1,2,7,0));edit.add(button("Editar ficha",this::editSelected,true));edit.add(button("Eliminar",this::deleteSelected,false));right.add(edit,BorderLayout.SOUTH);
        JSplitPane split=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,left,right);split.setResizeWeight(0.67);split.setBorder(null);split.setDividerSize(9);root.add(split);
        JLabel footer=new JLabel("Almacenamiento local · "+store.dir);footer.setForeground(MUTED);JPanel foot=new JPanel(new BorderLayout(8,0));foot.add(footer,BorderLayout.CENTER);foot.add(button("Buscar actualizaciones",this::updates,false),BorderLayout.EAST);root.add(foot,BorderLayout.SOUTH);refreshCategories();refreshList();
    }
    private JButton button(String text,Runnable r,boolean primary){JButton b=new JButton(text);b.setMargin(new Insets(8,12,8,12));if(primary){b.setBackground(GREEN);b.setForeground(BG);b.setFont(b.getFont().deriveFont(Font.BOLD));}b.addActionListener(e->r.run());return b;}
    private void error(Exception e){JOptionPane.showMessageDialog(this,e.getMessage()==null?e.toString():e.getMessage(),"No se pudo completar",JOptionPane.ERROR_MESSAGE);}
    private void message(String s){JOptionPane.showMessageDialog(this,s,"Katalog",JOptionPane.INFORMATION_MESSAGE);}
    private void refreshCategories(){refreshing=true;Object cat=categories.getSelectedItem(),state=states.getSelectedItem();categories.removeAllItems();categories.addItem("Todas");store.data.getJSONObject("categories").keys().forEachRemaining(categories::addItem);if(cat!=null)categories.setSelectedItem(cat);states.removeAllItems();states.addItem("Todos");for(String s:DesktopStore.STATES)states.addItem(s);if(state!=null)states.setSelectedItem(state);refreshing=false;}
    private static String norm(String value){return Normalizer.normalize(value,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT);}
    private void refreshList(){if(refreshing||table==null)return;try{visible=new ArrayList<>();listModel.setRowCount(0);String q=norm(search.getText()).trim();Object cat=categories.getSelectedItem(),state=states.getSelectedItem();
        for(JSONObject o:store.list()){
            if(cat!=null&&!"Todas".equals(cat)&&!cat.equals(o.getString("category")))continue;if(state!=null&&!"Todos".equals(state)&&!state.equals(DesktopStore.field(o,"Estado")))continue;
            String hay=norm(o.getString("category")+" "+o.getJSONObject("fields").toString());boolean matches=true;for(String word:q.split("\\s+"))if(!hay.contains(word)){matches=false;break;}if(!matches)continue;
            visible.add(o);listModel.addRow(new Object[]{DesktopStore.field(o,"Título"),o.getString("category"),DesktopStore.field(o,"Autor / artista"),DesktopStore.field(o,"Estado"),DesktopStore.field(o,"Año")});
        }count.setText(visible.size()+" de "+store.data.getJSONArray("items").length()+" fichas");showSelected();}catch(Exception e){error(e);}}
    private JSONObject selected(){int i=table.getSelectedRow();return i<0?null:visible.get(table.convertRowIndexToModel(i));}
    private void showSelected(){JSONObject o=selected();cover.setIcon(null);cover.setText("Sin carátula");if(o==null){title.setText("Selecciona una ficha");subtitle.setText(" ");detail.setText("");return;}
        title.setText(DesktopStore.field(o,"Título"));subtitle.setText(o.optString("category")+" · "+DesktopStore.field(o,"Estado"));JSONArray photos=o.getJSONArray("photos");if(photos.length()>0)try{BufferedImage b=preview(store.photo(photos.getString(0)));if(b!=null){cover.setIcon(new ImageIcon(b));cover.setText("");}else cover.setText("Formato de imagen no previsualizable");}catch(Exception e){cover.setText("Carátula no disponible");}
        JSONObject f=o.getJSONObject("fields");StringBuilder text=new StringBuilder();LinkedHashSet<String> keys=new LinkedHashSet<>(Arrays.asList(DesktopStore.COMMON));f.keys().forEachRemaining(keys::add);for(String k:keys){String v=f.optString(k);if(!v.isBlank()&&!hidden(k))text.append(k).append("\n").append(v).append("\n\n");}text.append("Fotografías: ").append(photos.length());detail.setText(text.toString());detail.setCaretPosition(0);
    }
    private static boolean hidden(String k){return k.equals("Historial de préstamos")||k.equals("Historial de valor");}
    private static BufferedImage preview(Path path)throws Exception{
        try(ImageInputStream stream=ImageIO.createImageInputStream(path.toFile())){if(stream==null)return null;Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())return null;ImageReader r=readers.next();try{r.setInput(stream,true,true);int w=r.getWidth(0),h=r.getHeight(0);if(w<1||h<1||w>20000||h>20000)throw new IOException("Imagen demasiado grande");ImageReadParam p=r.getDefaultReadParam();int step=Math.max(1,Math.max(w,h)/500);p.setSourceSubsampling(step,step,0,0);BufferedImage img=r.read(0,p);double scale=Math.min(230.0/img.getHeight(),260.0/img.getWidth());int nw=Math.max(1,(int)(img.getWidth()*scale)),nh=Math.max(1,(int)(img.getHeight()*scale));BufferedImage b=new BufferedImage(nw,nh,BufferedImage.TYPE_INT_RGB);Graphics2D g=b.createGraphics();g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);g.drawImage(img,0,0,nw,nh,null);g.dispose();return b;}finally{r.dispose();}}
    }
    private void create(){String cat=Objects.toString(categories.getSelectedItem(),"Libros");if(cat.equals("Todas"))cat="Libros";editor(DesktopStore.item(cat));}
    private void editSelected(){JSONObject o=selected();if(o!=null)editor(o);else message("Selecciona una ficha.");}
    private void newCategory(){String name=JOptionPane.showInputDialog(this,"Nombre de la categoría");if(name==null||name.trim().isEmpty())return;try{store.category(name.trim());refreshCategories();categories.setSelectedItem(name.trim());refreshList();}catch(Exception e){error(e);}}
    private void editor(JSONObject original){
        try{JSONObject item=SyncEngine.copy(original);JSONObject fields=item.getJSONObject("fields");JDialog dlg=new JDialog(this,"Ficha de colección",true);dlg.setSize(740,650);dlg.setLocationRelativeTo(this);
            JPanel p=new JPanel(new BorderLayout(8,8));p.setBorder(new EmptyBorder(12,12,12,12));dlg.setContentPane(p);
            JComboBox<String> cat=new JComboBox<>();store.data.getJSONObject("categories").keys().forEachRemaining(cat::addItem);cat.setSelectedItem(item.getString("category"));JPanel top=new JPanel(new BorderLayout(8,0));top.add(new JLabel("Categoría"),BorderLayout.WEST);top.add(cat);p.add(top,BorderLayout.NORTH);
            DefaultTableModel model=new DefaultTableModel(new Object[]{"Campo","Valor"},0){public boolean isCellEditable(int r,int c){return c==1;}};
            LinkedHashSet<String> keys=new LinkedHashSet<>(Arrays.asList(DesktopStore.COMMON));JSONArray special=store.data.getJSONObject("categories").optJSONArray(item.getString("category"));for(int i=0;special!=null&&i<special.length();i++)keys.add(special.getString(i));fields.keys().forEachRemaining(keys::add);for(String key:keys)if(!hidden(key))model.addRow(new Object[]{key,fields.optString(key)});
            JTable form=new JTable(model);form.setRowHeight(29);form.putClientProperty("terminateEditOnFocusLost",Boolean.TRUE);form.getColumnModel().getColumn(0).setPreferredWidth(240);form.getColumnModel().getColumn(1).setPreferredWidth(460);JScrollPane scroll=new JScrollPane(form);p.add(scroll,BorderLayout.CENTER);
            DefaultListModel<String> imageModel=new DefaultListModel<>();JSONArray a=item.getJSONArray("photos");for(int i=0;i<a.length();i++)imageModel.addElement(a.getString(i));JList<String> images=new JList<>(imageModel);images.setVisibleRowCount(3);images.setCellRenderer((list,value,index,selected,focus)->{JLabel label=new JLabel((index==0?"Portada · ":"Foto "+(index+1)+" · ")+value.substring(0,12));label.setOpaque(true);label.setBackground(selected?LINE:PANEL);label.setForeground(INK);return label;});
            JPanel bottom=new JPanel(new BorderLayout(7,7));JPanel fieldActions=new JPanel(new FlowLayout(FlowLayout.LEFT));fieldActions.add(button("+ Campo personalizado",()->{String k=JOptionPane.showInputDialog(dlg,"Nombre del campo");if(k==null||k.trim().isEmpty()||hidden(k.trim()))return;for(int i=0;i<model.getRowCount();i++)if(k.trim().equals(model.getValueAt(i,0)))return;model.addRow(new Object[]{k.trim(),""});},false));bottom.add(fieldActions,BorderLayout.NORTH);
            JPanel photos=new JPanel(new BorderLayout(5,4));photos.add(new JLabel("Fotografías (primera = carátula)"),BorderLayout.NORTH);photos.add(new JScrollPane(images));JPanel photoActions=new JPanel(new GridLayout(3,1,4,4));
            photoActions.add(button("Añadir foto",()->{if(imageModel.size()>=12){message("Máximo 12 fotografías.");return;}JFileChooser f=new JFileChooser();f.setFileFilter(new FileNameExtensionFilter("Imágenes","jpg","jpeg","png","gif","bmp","webp"));if(f.showOpenDialog(dlg)==JFileChooser.APPROVE_OPTION)try{Path path=f.getSelectedFile().toPath();if(preview(path)==null)throw new IOException("Formato de imagen no compatible");String id=store.addPhoto(DesktopStore.readLimited(path,PortableArchive.MAX_IMAGE));imageModel.addElement(id);}catch(Exception e){error(e);}},false));
            photoActions.add(button("Hacer portada",()->{int row=images.getSelectedIndex();if(row>0){String id=imageModel.remove(row);imageModel.add(0,id);images.setSelectedIndex(0);}},false));photoActions.add(button("Quitar foto",()->{int row=images.getSelectedIndex();if(row>=0)imageModel.remove(row);},false));photos.add(photoActions,BorderLayout.EAST);bottom.add(photos);
            JPanel save=new JPanel(new FlowLayout(FlowLayout.RIGHT));save.add(button("Cancelar",dlg::dispose,false));save.add(button("Guardar ficha",()->{try{if(form.isEditing()&&!form.getCellEditor().stopCellEditing())return;for(int i=0;i<model.getRowCount();i++)fields.put(model.getValueAt(i,0).toString(),Objects.toString(model.getValueAt(i,1),""));if(fields.optString("Título").trim().isEmpty())throw new IOException("Escribe un título");item.put("category",cat.getSelectedItem().toString());JSONArray refs=new JSONArray();for(int i=0;i<imageModel.size();i++)refs.put(imageModel.get(i));item.put("photos",refs);store.save(item);dlg.dispose();refreshCategories();refreshList();}catch(Exception e){error(e);}},true));bottom.add(save,BorderLayout.SOUTH);p.add(bottom,BorderLayout.SOUTH);dlg.setVisible(true);
        }catch(Exception e){error(e);}
    }
    private void deleteSelected(){JSONObject o=selected();if(o==null)return;if(JOptionPane.showConfirmDialog(this,"¿Eliminar «"+DesktopStore.field(o,"Título")+"»? El borrado podrá propagarse al sincronizar.","Eliminar ficha",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION)try{store.delete(o.getString("id"));refreshList();}catch(Exception e){error(e);}}
    private <T> void work(String title,Callable<T> operation,Consumer<T> finished){
        JDialog dlg=new JDialog(this,title,true);dlg.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);JPanel p=new JPanel(new BorderLayout(8,8));p.setBorder(new EmptyBorder(20,20,20,20));p.add(new JLabel(title),BorderLayout.NORTH);JProgressBar bar=new JProgressBar();bar.setIndeterminate(true);p.add(bar);dlg.setContentPane(p);dlg.pack();dlg.setLocationRelativeTo(this);
        SwingWorker<T,Void> worker=new SwingWorker<>(){protected T doInBackground()throws Exception{return operation.call();}protected void done(){dlg.dispose();try{finished.accept(get());}catch(Exception e){Throwable cause=e.getCause();error(cause instanceof Exception?(Exception)cause:e);}}};worker.execute();dlg.setVisible(true);
    }
    private Path chooseFile(boolean save,String name,String... extensions){JFileChooser f=new JFileChooser();f.setFileFilter(new FileNameExtensionFilter("Archivos Katalog",extensions));if(save)f.setSelectedFile(new File(name));int option=save?f.showSaveDialog(this):f.showOpenDialog(this);if(option!=JFileChooser.APPROVE_OPTION)return null;Path p=f.getSelectedFile().toPath();if(save&&!p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith("."+extensions[0]))p=p.resolveSibling(p.getFileName()+"."+extensions[0]);if(save&&Files.exists(p)&&JOptionPane.showConfirmDialog(this,"¿Reemplazar "+p.getFileName()+"?","Confirmar",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return null;return p;}
    private void openUrl(String url){try{if(!Desktop.isDesktopSupported()||!Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))throw new IOException("Abre esta dirección en el navegador: "+url);Desktop.getDesktop().browse(java.net.URI.create(url));}catch(Exception e){error(e);}}
    private void updates(){work("Consultando versiones estables…",DesktopUpdates::check,candidate->{
        if(candidate==null){message("No se encontró un instalador estable para este sistema. Consulta Releases.");return;}
        if(candidate.version.compareTo(DesktopUpdates.Version.parse(DesktopUpdates.VERSION))<=0){message("Katalog "+DesktopUpdates.VERSION+" está actualizado.");return;}
        String[] options={"Descargar actualización","Ver lanzamiento","Cancelar"};
        int answer=JOptionPane.showOptionDialog(this,"Katalog "+candidate.version+" está disponible.\nCierra Katalog antes de instalar el paquete nuevo. Los datos se conservan en el mismo directorio local.\nRecomendamos exportar un respaldo antes de actualizar.","Actualización disponible",JOptionPane.DEFAULT_OPTION,JOptionPane.INFORMATION_MESSAGE,null,options,options[0]);
        if(answer==0)openUrl(candidate.download);else if(answer==1)openUrl(candidate.release);
    });}
    private void lan(){try{new DesktopLanDialog(this,store,()->{refreshCategories();refreshList();}).setVisible(true);}catch(Exception e){error(e);}}
    private void export(){Path path=chooseFile(true,"katalog-"+java.time.LocalDate.now()+".katalog","katalog");if(path!=null)work("Exportando catálogo…",()->{store.exportFile(path);return path;},p->message("Archivo guardado: "+p));}
    private static final class Incoming{Path file;PortableArchive.Manifest manifest;SyncEngine.Plan plan;}
    private void importFile(){Path path=chooseFile(false,"","katalog","zip");if(path==null)return;work("Revisando archivo…",()->{Incoming in=new Incoming();in.file=path;try(InputStream s=Files.newInputStream(path)){in.manifest=PortableArchive.inspect(s);}in.plan=SyncEngine.plan(store.data,in.manifest.catalog);return in;},this::review);}
    private void review(Incoming in){try{
        Map<String,SyncEngine.Choice> choices=new LinkedHashMap<>();for(SyncEngine.Conflict c:in.plan.conflicts){JTextArea comparison=new JTextArea("LOCAL:\n"+describe(c.local)+"\n\nEXTERNA:\n"+describe(c.remote),18,65);comparison.setEditable(false);comparison.setLineWrap(true);comparison.setWrapStyleWord(true);String[] opts=c.canBoth()?new String[]{"Local","Externa","Ambas","Cancelar"}:new String[]{"Local","Externa","Cancelar"};
            int n=JOptionPane.showOptionDialog(this,new JScrollPane(comparison),"Conflicto: "+c.title(),JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,opts,opts[opts.length-1]);if(n<0||n==opts.length-1)return;choices.put(c.id,n==0?SyncEngine.Choice.LOCAL:n==1?SyncEngine.Choice.REMOTE:SyncEngine.Choice.BOTH);}
        String summary=in.plan.additions+" nuevas · "+in.plan.updates+" actualizadas · "+in.plan.deletions+" eliminadas\n"+in.plan.conflicts.size()+" conflictos resueltos\nLas fichas ausentes no se eliminan. ¿Aplicar cambios?";
        if(JOptionPane.showConfirmDialog(this,summary,"Confirmar sincronización",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
        work("Verificando fotografías y guardando…",()->{store.importFile(in.file,in.manifest,in.plan,choices);return true;},ok->{refreshCategories();refreshList();message("Sincronización completada.");});
    }catch(Exception e){error(e);}}
    private static String describe(JSONObject o){return o==null?"Ficha eliminada":o.getJSONObject("fields").toString(2)+"\nFotografías: "+o.getJSONArray("photos");}
    private static String cell(String s){String t=s.stripLeading();if(!t.isEmpty()&&"=+-@".indexOf(t.charAt(0))>=0)s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
    private void csv(){Path path=chooseFile(true,"katalog-inventario.csv","csv");if(path==null)return;List<JSONObject> items=new ArrayList<>(visible);work("Exportando inventario…",()->{
        LinkedHashSet<String> keys=new LinkedHashSet<>(Arrays.asList(DesktopStore.COMMON));for(JSONObject o:items)o.getJSONObject("fields").keys().forEachRemaining(keys::add);keys.removeIf(DesktopApp::hidden);StringBuilder buf=new StringBuilder("Categoría");for(String k:keys)buf.append(',').append(cell(k));buf.append("\r\n");
        for(JSONObject o:items){buf.append(cell(o.getString("category")));for(String k:keys)buf.append(',').append(cell(DesktopStore.field(o,k)));buf.append("\r\n");}DesktopStore.atomic(path.toAbsolutePath(),buf.toString().getBytes(StandardCharsets.UTF_8));return path;},p->message("Inventario exportado: "+p));}
}
