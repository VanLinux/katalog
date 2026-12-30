package com.vanlinux.katalog;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import org.json.*;
import java.io.*;
import java.util.*;

public class MainActivity extends androidx.fragment.app.FragmentActivity {
    private static final int IMPORT=30, EXPORT_JSON=31, EXPORT_CSV=32, PICK=33, CAMERA=34, EXPORT_ZIP=35, EXPORT_KATALOG=36, EXPORT_CSV_DATA=37, REPORT_HTML=38, REPORT_METRICS=39, REPORT_INVENTORY=40, SYNC_IMPORT=41, GOODREADS_IMPORT=42, GOODREADS_EXPORT=43, DIGITAL_FILE=44;
    private Goodreads.Export pendingGoodreadsExport;
    private Catalog catalog;
    private LanSync.Host lanHost;
    private SyncSource lanPending;
    private String lanAuto;
    private boolean lanScanning;
    private int lanGeneration;
    private final Handler lanHandler=new Handler(Looper.getMainLooper());
    private final Runnable lanTick=this::lanTimer;
    private void lanTimer(){if(lanAuto!=null&&screen.equals("lan")&&resumed&&!locked){lanHandler.postDelayed(lanTick,120000);if(!busy)lanPull(lanAuto,true);}}
    private AppLock appLock;
    private Dialog lockDialog;
    private TextView gateMessage,gateSubmit;
    private boolean locked,stopped,resumed,pinBusy,biometricBusy,gateWaiting;
    private long stoppedAt=-1;
    private Bundle initialState;
    private androidx.biometric.BiometricPrompt biometricPrompt;
    private final Handler gateHandler=new Handler(Looper.getMainLooper());
    private final Runnable gateTick=this::tickGate;
    private final ArrayDeque<Runnable> pending=new ArrayDeque<>();
    private static final String IDENTIFIER="Identificador (ISBN / ISSN / EAN / UPC)";
    private File captureFile;
    private boolean busy;
    private int pageLimit=48;
    private boolean dark=true, grid=true;
    private int bg, surface, text, muted, accent, green, line;
    private LinearLayout root, results, photoStrip;
    private ScrollView content;
    private String query="", sort="Recientes", screen="home";
    private CatalogFilter advanced=new CatalogFilter();
    private boolean statsFiltered=false,reportFiltered=false;
    private JSONObject draft;
    private final Map<String, EditText> inputs=new LinkedHashMap<>();
    private Spinner stateInput;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        dark=getPreferences(0).getBoolean("dark",true);grid=getPreferences(0).getBoolean("grid",true);colors();
        appLock=new AppLock(this);applySecurityWindow();makeBiometricPrompt();
        if(appLock.enabled()){locked=true;initialState=state;base();label(root,"katalog",30,green,true);}
        else initializeCatalog(state);
    }
    private void initializeCatalog(Bundle state){
        try {
            catalog=new Catalog(this);
            File[] stale=getCacheDir().listFiles((dir,name)->name.startsWith("lan-sync-")&&name.endsWith(".katalog"));if(stale!=null)for(File f:stale)if(System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
            if(state!=null){query=state.getString("searchQuery","");sort=state.getString("sort","Recientes");statsFiltered=state.getBoolean("statsFiltered");reportFiltered=state.getBoolean("reportFiltered");try{advanced=CatalogFilter.fromJson(new JSONObject(state.getString("advanced","{}")));}catch(Exception ignored){advanced=new CatalogFilter();}}
            if(state!=null&&state.getString("draft")!=null){
                draft=new JSONObject(state.getString("draft"));
                String capture=state.getString("capture");if(capture!=null)captureFile=new File(capture);
                editor();
            }else {home();if(catalog.migrated)notice("Catálogo migrado a SQLite");}
        }
        catch(Exception e){base();label(root,"No se pudo abrir Katalog",26,text,true);label(root,"Los datos no se han sobrescrito. "+e.getMessage(),15,muted,false);}
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        if(catalog==null&&initialState!=null){for(String k:Arrays.asList("searchQuery","sort","advanced","draft","capture")){String v=initialState.getString(k);if(v!=null)b.putString(k,v);}b.putBoolean("statsFiltered",initialState.getBoolean("statsFiltered"));b.putBoolean("reportFiltered",initialState.getBoolean("reportFiltered"));return;}
        b.putString("searchQuery",query);b.putString("sort",sort);b.putBoolean("statsFiltered",statsFiltered);b.putBoolean("reportFiltered",reportFiltered);try{b.putString("advanced",advanced.toJson().toString());}catch(Exception ignored){}
        if(draft!=null&&screen.equals("editor")){collect();b.putString("draft",draft.toString());}
        if(captureFile!=null)b.putString("capture",captureFile.getAbsolutePath());
    }
    @Override protected void onDestroy(){stopLanHost();lanHandler.removeCallbacks(lanTick);if(lanPending!=null&&!busy)lanPending.close();gateHandler.removeCallbacks(gateTick);if(lockDialog!=null)lockDialog.dismiss();if(catalog!=null&&!busy)catalog.close();super.onDestroy();}
    private <T> void task(String title,Callable<T> operation,java.util.function.Consumer<T> completed){
        if(busy){notice("Espera a que termine la operación");return;}
        busy=true;ProgressDialog progress=new ProgressDialog(this);progress.setMessage(title);progress.setCancelable(false);if(appLock!=null&&appLock.enabled()&&progress.getWindow()!=null)progress.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);progress.show();
        new Thread(()->{
            T value=null;Exception failure=null;
            try{value=operation.call();}catch(Exception e){failure=e;}
            final T result=value;final Exception err=failure;
            runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing()){if(result instanceof LanSync.Host)((LanSync.Host)result).close();if(result instanceof SyncSource)((SyncSource)result).close();if(lanPending!=null)lanPending.close();if(catalog!=null)catalog.close();return;}progress.dismiss();afterUnlock(()->{if(err!=null){applySecurityWindow();error(err);}else completed.accept(result);});});
        },"katalog-worker").start();
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(!locked&&catalog!=null&&screen.equals("home"))home();else if(!locked&&catalog!=null&&screen.equals("stats"))stats();}
    private int d(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private int c(String s){return Color.parseColor(s);}
    private void colors(){
        bg=c(dark?"#282828":"#fbf1c7");surface=c(dark?"#3c3836":"#ebdbb2");text=c(dark?"#ebdbb2":"#3c3836");muted=c(dark?"#bdae93":"#665c54");accent=c(dark?"#fabd2f":"#9d6505");green=c(dark?"#b8bb26":"#79740e");line=c(dark?"#504945":"#d5c4a1");
    }
    private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(d(radius));return g;}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void base(){
        root=col();root.setBackgroundColor(bg);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft()+d(18),i.getSystemWindowInsetTop()+d(12),i.getSystemWindowInsetRight()+d(18),i.getSystemWindowInsetBottom()+d(10));return i;});
        root.setPadding(d(18),d(12),d(18),d(12));setContentView(root);root.requestApplyInsets();
        if(Build.VERSION.SDK_INT<35){getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);}
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private TextView label(LinearLayout parent,String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setFontFeatureSettings("kern");if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);parent.addView(t);return t;
    }
    private void gap(LinearLayout parent,int n){View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(1,d(n)));}
    private TextView button(String title,boolean primary,Runnable click){
        TextView b=new TextView(this);b.setText(title);b.setTextColor(primary?bg:text);b.setTextSize(14);b.setGravity(Gravity.CENTER);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setMinHeight(d(48));b.setPadding(d(12),d(7),d(12),d(7));b.setBackground(shape(primary?green:surface,11));b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->click.run());return b;
    }
    private void action(LinearLayout p,String s,boolean primary,Runnable click){p.addView(button(s,primary,click),new LinearLayout.LayoutParams(-1,-2));gap(p,8);}
    private void pair(LinearLayout p,String a,Runnable x,String b,Runnable y){
        LinearLayout r=row();r.addView(button(a,false,x),new LinearLayout.LayoutParams(0,-2,1));View spacer=new View(this);r.addView(spacer,new LinearLayout.LayoutParams(d(8),1));r.addView(button(b,false,y),new LinearLayout.LayoutParams(0,-2,1));p.addView(r);gap(p,8);
    }
    private LinearLayout scrolling(){
        content=new ScrollView(this);content.setFillViewport(true);content.setClipToPadding(false);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));LinearLayout inner=col();content.addView(inner);return inner;
    }
    private void heading(String title,String subtitle,Runnable back){
        if(back!=null){TextView b=button("‹  Colección",false,back);root.addView(b,new LinearLayout.LayoutParams(-2,-2));gap(root,10);}
        label(root,title,30,text,true);if(!subtitle.isEmpty())label(root,subtitle,14,muted,false);gap(root,12);
    }
    private EditText input(String value,String hint,boolean multiline){
        EditText e=new EditText(this);e.setTextColor(text);e.setHintTextColor(muted);e.setTextSize(16);e.setHint(hint);e.setBackground(shape(surface,10));e.setPadding(d(12),d(10),d(12),d(10));e.setMinHeight(d(48));e.setSingleLine(!multiline);if(multiline)e.setMinLines(3);e.setText(value);return e;
    }
    private void choose(String title,List<String> choices,java.util.function.Consumer<String> next){
        secureDialog().setTitle(title).setItems(choices.toArray(new String[0]),(dlg,idx)->next.accept(choices.get(idx))).setNegativeButton("Cancelar",null).show();
    }
    private AlertDialog.Builder secureDialog(){
        return new AlertDialog.Builder(this){
            @Override public AlertDialog create(){AlertDialog dlg=super.create();if(appLock!=null&&appLock.enabled()&&dlg.getWindow()!=null)dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);return dlg;}
            @Override public AlertDialog show(){AlertDialog dlg=super.show();if(appLock!=null&&appLock.enabled()&&dlg.getWindow()!=null)dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);return dlg;}
        };
    }
    private void notice(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private void error(Exception e){secureDialog().setTitle("No se pudo completar").setMessage(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()).setPositiveButton("Aceptar",null).show();}
    private void home(){
        screen="home";draft=null;pageLimit=48;base();
        LinearLayout top=row();TextView title=label(top,"katalog",30,text,true);title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        top.addView(button(dark?"Modo claro":"Modo oscuro",false,()->{dark=!dark;getPreferences(0).edit().putBoolean("dark",dark).apply();colors();home();}));root.addView(top);gap(root,8);
        EditText search=input(query,"Buscar título, autor, ISBN, etiqueta…",false);root.addView(search);gap(root,8);
        pair(root,"Filtros"+(advanced.count()>0?" ("+advanced.count()+")":""),this::filters,(grid?"Carátulas":"Lista")+" · Opciones",this::options);
        if(advanced.count()>0){LinearLayout active=row();TextView summary=label(active,advanced.description(""),12,muted,false);summary.setMaxLines(2);summary.setEllipsize(TextUtils.TruncateAt.END);summary.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));active.addView(button("Quitar",false,()->{advanced=new CatalogFilter();home();}));root.addView(active);gap(root,5);}
        results=scrolling();populate();
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){query=s.toString();pageLimit=48;populate();} public void afterTextChanged(Editable e){}});
        gap(root,6);action(root,"+  Nuevo registro",true,this::newItem);
        triple(root,"Colecciones",this::collections,"Estadísticas",this::stats,"Administrar",this::manage);
    }
    private List<JSONObject> filtered(){
        List<JSONObject> all=catalog.list();all.removeIf(o->!advanced.matches(o,query));
        Comparator<JSONObject> byTitle=Comparator.comparing(o->CatalogFilter.norm(Catalog.title(o)));
        if(sort.equals("Título A–Z"))all.sort(byTitle);else if(sort.equals("Título Z–A"))all.sort(byTitle.reversed());
        else if(sort.equals("Año"))all.sort(Comparator.comparing((JSONObject o)->CatalogFilter.year(Catalog.field(o,"Año")),Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(byTitle));
        else if(sort.equals("Autor A–Z"))all.sort(Comparator.comparing((JSONObject o)->CatalogFilter.norm(Catalog.field(o,"Autor / artista"))).thenComparing(byTitle));
        else if(sort.equals("Adquisición reciente"))all.sort(Comparator.comparing((JSONObject o)->CatalogFilter.date(Catalog.field(o,"Fecha de adquisición")),Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(byTitle));
        else if(sort.equals("Categoría"))all.sort(Comparator.comparing((JSONObject o)->CatalogFilter.norm(o.optString("category"))).thenComparing(byTitle));
        else all.sort(Comparator.comparingLong((JSONObject o)->o.optLong("updatedAt")).reversed());
        return all;
    }
    private void populate(){
        results.removeAllViews();List<JSONObject> all=filtered();
        label(results,all.size()+" de "+catalog.items().length()+" fichas",13,muted,false);gap(results,6);
        if(all.isEmpty()){gap(results,24);label(results,catalog.items().length()==0?"Tu colección empieza aquí":"No hay coincidencias",21,text,true);gap(results,8);label(results,catalog.items().length()==0?"Añade tu primer libro, disco, cómic u otro objeto.":"Cambia los filtros o la búsqueda.",15,muted,false);return;}
        int shown=Math.min(pageLimit,all.size());
        int width=(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);
        int cols=grid?Math.max(1,Math.min(6,(width-36)/145)):1;
        LinearLayout r=null;
        for(int i=0;i<shown;i++){if(i%cols==0){r=row();r.setGravity(Gravity.TOP);results.addView(r);gap(results,10);}
            JSONObject item=all.get(i);LinearLayout card=grid?col():row();card.setPadding(d(10),d(10),d(10),d(10));card.setBackground(shape(surface,12));card.setOnClickListener(v->detail(item));card.setClickable(true);card.setFocusable(true);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.setMargins(d(3),0,d(3),0);r.addView(card,cp);
            ImageView cover=cover(item);card.addView(cover,grid?new LinearLayout.LayoutParams(-1,d(155)):new LinearLayout.LayoutParams(d(58),d(76)));
            LinearLayout info=col();if(grid){gap(card,8);card.addView(info);}else{LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.setMargins(d(12),0,0,0);card.addView(info,ip);}
            label(info,item.optString("category"),11,accent,true);
            TextView title=label(info,Catalog.title(item),17,text,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            TextView author=label(info,Catalog.field(item,"Autor / artista"),13,muted,false);author.setMaxLines(1);author.setEllipsize(TextUtils.TruncateAt.END);
            label(info,Catalog.field(item,"Estado"),12,green,false);
        }
        if(r!=null && shown%cols!=0)for(int i=shown%cols;i<cols;i++)r.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        if(shown<all.size()){label(results,shown+" de "+all.size()+" registros",13,muted,false);action(results,"Mostrar más",false,()->{pageLimit+=48;populate();});}
    }
    private ImageView cover(JSONObject item){
        ImageView image=new ImageView(this);image.setBackground(shape(line,8));image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        JSONArray a=item.optJSONArray("photos");if(a!=null&&a.length()>0){Bitmap b=catalog.photos.preview(a.optString(0),true);if(b!=null){image.setImageBitmap(b);return image;}}
        image.setImageResource(android.R.drawable.ic_menu_gallery);image.setColorFilter(muted);image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);image.setContentDescription("Sin fotografía");return image;
    }
    private void newItem(){List<String> choices=new ArrayList<>(catalog.categories());choices.add("+ Crear tipo de objeto");choose("Tipo de objeto",choices,s->{if(s.equals("+ Crear tipo de objeto")){newType(true);return;}try{draft=catalog.newItem(s);editor();}catch(Exception e){error(e);}});}
    private void newType(boolean createItem){
        askText("Nuevo tipo de objeto","Nombre de la categoría",name->{List<String> templates=new ArrayList<>();templates.add("En blanco");templates.addAll(catalog.categories());choose("Plantilla de campos",templates,source->{try{catalog.cloneCategory(name,source.equals("En blanco")?"":source);if(createItem){draft=catalog.newItem(name);editor();}else fieldSettings(name);}catch(Exception e){error(e);}});});
    }
    private void open(JSONObject item){try{draft=Catalog.copy(item);editor();}catch(Exception e){error(e);}}
    private void editor(){
        screen="editor";base();inputs.clear();stateInput=null;
        heading("Ficha",draft.optString("category"),this::confirmBack);LinearLayout body=scrolling();
        photoStrip=col();body.addView(photoStrip);showPhotos();pair(body,"Tomar foto",this::camera,"Elegir imagen",this::pick);
        pair(body,"Escanear código",this::scan,"Consultar ISBN",this::askIsbn);
        action(body,"Buscar metadatos",true,this::metadata);
        JSONObject values=draft.optJSONObject("fields");LinkedHashSet<String> fields=new LinkedHashSet<>(Arrays.asList(Catalog.COMMON));
        JSONArray template=catalog.cats().optJSONArray(draft.optString("category"));for(int i=0;template!=null&&i<template.length();i++)fields.add(template.optString(i));
        CollectionTypes.augmentFields(fields,draft.optString("category"));
        values.keys().forEachRemaining(fields::add);
        if(CollectionTypes.readable(draft))action(body,"Vincular ejemplar de la misma obra",false,this::linkDraft);
        if(fields.contains(CollectionTypes.FILE))action(body,"Vincular archivo digital",false,this::pickDigitalFile);
        for(String k:fields){if(CollectorTools.hidden(k)||k.equals(CollectionTypes.LINK))continue;if("Estado".equals(k)){label(body,k,13,muted,true);stateInput=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Catalog.STATES);stateInput.setAdapter(a);int pos=Arrays.asList(Catalog.STATES).indexOf(values.optString(k));stateInput.setSelection(Math.max(0,pos));stateInput.setBackground(shape(surface,10));body.addView(stateInput,new LinearLayout.LayoutParams(-1,d(48)));gap(body,10);continue;}
            JSONObject rule=FieldRules.rule(catalog.data,draft.optString("category"),k);label(body,k.equals("Título")||rule.optBoolean("required")?k+" *":k,13,muted,true);gap(body,4);EditText edit=input(values.optString(k),k,k.equals("Notas"));typeInput(edit,rule);if(k.equals("Estado de lectura")&&CollectionTypes.readable(draft)){edit.setFocusable(false);edit.setOnClickListener(v->choose("Estado de lectura",Arrays.asList(CollectionTypes.READING),edit::setText));}body.addView(edit);inputs.put(k,edit);gap(body,10);}
        action(body,"+  Campo de esta ficha",false,()->{collect();askText("Nuevo campo","Nombre",name->{if(CollectorTools.hidden(name)||draft.optJSONObject("fields").has(name)||Arrays.asList(Catalog.COMMON).contains(name)){notice("Ese campo ya existe");return;}try{draft.optJSONObject("fields").put(name,"");editor();}catch(Exception e){error(e);}});});
        if(catalog.list().stream().anyMatch(o->o.optString("id").equals(draft.optString("id"))))action(body,"Eliminar registro",false,()->secureDialog().setTitle("Eliminar registro").setMessage("Se eliminará esta ficha y sus fotografías.").setNegativeButton("Cancelar",null).setPositiveButton("Eliminar",(a,b)->{try{catalog.delete(draft.optString("id"));home();}catch(Exception e){error(e);}}).show());
        gap(root,8);action(root,"Guardar registro",true,this::saveDraft);
    }
    private void collect(){if(draft==null)return;try{JSONObject f=draft.getJSONObject("fields");for(Map.Entry<String,EditText> e:inputs.entrySet())f.put(e.getKey(),e.getValue().getText().toString().trim());if(stateInput!=null)f.put("Estado",stateInput.getSelectedItem().toString());}catch(JSONException e){throw new IllegalStateException(e);}}
    private void saveDraft(){collect();if(Catalog.title(draft).trim().isEmpty()){notice("Escribe un título");return;}
        Set<String> codes=Catalog.codes(draft);for(JSONObject other:catalog.list())if(!other.optString("id").equals(draft.optString("id"))&&!Collections.disjoint(codes,Catalog.codes(other))){secureDialog().setTitle("Posible duplicado").setMessage("Coincide un código con "+Catalog.title(other)+". ¿Guardar otro ejemplar?").setNegativeButton("Revisar",null).setPositiveButton("Guardar",(a,b)->persist()).show();return;}persist();}
    private void persist(){try{for(JSONObject old:catalog.list())if(old.optString("id").equals(draft.optString("id"))&&CollectorTools.borrowed(old)!=CollectorTools.borrowed(draft)){throw new IOException("Usa Registrar préstamo o Registrar devolución en la ficha de detalle");}if(CollectorTools.borrowed(draft)&&catalog.list().stream().noneMatch(o->o.optString("id").equals(draft.optString("id"))))throw new IOException("Guarda primero la ficha y registra el préstamo desde el detalle");catalog.save(draft);((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);home();notice("Registro guardado");}catch(Exception e){error(e);}}
    private void confirmBack(){secureDialog().setTitle("Salir de la ficha").setMessage("Los cambios sin guardar se perderán.").setNegativeButton("Seguir editando",null).setPositiveButton("Salir",(a,b)->home()).show();}
    private void showPhotos(){
        photoStrip.removeAllViews();JSONArray pics=draft.optJSONArray("photos");label(photoStrip,"Fotografías  ·  "+pics.length()+"/12",14,muted,true);gap(photoStrip,8);
        if(pics.length()==0){TextView t=label(photoStrip,"Sin carátula",20,muted,false);t.setGravity(Gravity.CENTER);t.setBackground(shape(surface,10));t.setHeight(d(125));}
        else {
            HorizontalScrollView h=new HorizontalScrollView(this);LinearLayout r=row();h.addView(r);photoStrip.addView(h);
            for(int i=0;i<pics.length();i++){
                int index=i;String ref=pics.optString(i);LinearLayout a=col();ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setImageBitmap(catalog.photos.preview(ref,true));img.setContentDescription("Fotografía "+(i+1));img.setOnClickListener(v->previewPhoto(ref));a.addView(img,new LinearLayout.LayoutParams(d(124),d(156)));
                if(i==0)label(a,"Portada",13,green,true);
                else a.addView(button("Hacer portada",false,()->{try{JSONArray moved=new JSONArray().put(ref);for(int j=0;j<pics.length();j++)if(j!=index)moved.put(pics.getString(j));draft.put("photos",moved);showPhotos();}catch(Exception e){error(e);}}));
                a.addView(button("Quitar",false,()->{pics.remove(index);showPhotos();}));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.setMargins(0,0,d(8),0);r.addView(a,p);
            }
        }
        gap(photoStrip,10);
    }
    private void previewPhoto(String ref){
        Bitmap b=catalog.photos.preview(ref,false);if(b==null){notice("Imagen no disponible");return;}
        ImageView view=new ImageView(this);view.setScaleType(ImageView.ScaleType.FIT_CENTER);view.setAdjustViewBounds(true);view.setImageBitmap(b);
        secureDialog().setView(view).setPositiveButton("Cerrar",null).show();
    }
    private boolean roomForPhoto(){if(draft.optJSONArray("photos").length()>=12){notice("Máximo: 12 fotografías");return false;}return true;}
    private void camera(){
        if(!roomForPhoto())return;collect();
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},60);return;}
        try{
            File dir=new File(getCacheDir(),"camera");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("No se pudo crear la carpeta de cámara");
            captureFile=File.createTempFile("capture-",".jpg",dir);
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".camera",captureFile);
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,uri);
            i.setClipData(ClipData.newRawUri("photo",uri));i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i,CAMERA);
        }catch(Exception e){if(captureFile!=null)captureFile.delete();captureFile=null;error(e);}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==60)afterUnlock(()->{if(draft!=null){if(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)camera();else notice("Permiso de cámara no concedido");}});}
    private void pick(){if(!roomForPhoto())return;collect();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);}
    private void addPhotoUri(Uri uri,File temporary){
        if(!roomForPhoto())return;
        task("Procesando fotografía…",()->{try{return catalog.photos.fromUri(uri);}finally{if(temporary!=null)temporary.delete();}},ref->{draft.optJSONArray("photos").put(ref);showPhotos();});
    }
    private void scan(){
        collect();
        new IntentIntegrator(this).setDesiredBarcodeFormats(Arrays.asList("EAN_13","EAN_8","UPC_A","UPC_E","CODE_128","CODE_39")).setPrompt("Alinea el código de barras dentro del recuadro").setBeepEnabled(false).setOrientationLocked(false).initiateScan();
    }
    private void scanned(String code){
        if(code==null||code.trim().isEmpty())return;String isbn=Isbn.canonical(code);
        try{collect();draft.getJSONObject("fields").put(IDENTIFIER,code);editor();
            if(isbn!=null)secureDialog().setTitle("ISBN detectado").setMessage(isbn+"\n¿Consultar Open Library? Se enviará únicamente el ISBN al servicio.").setNegativeButton("Solo guardar código",null).setPositiveButton("Consultar",(a,b)->lookup(isbn)).show();
            else notice("Código registrado. Puedes completar los datos manualmente.");
        }catch(Exception e){error(e);}
    }
    private void askIsbn(){
        collect();String current=Catalog.field(draft,IDENTIFIER);if(current.isEmpty())current=Catalog.field(draft,"ISBN-13");if(current.isEmpty())current=Catalog.field(draft,"ISBN-10");
        EditText e=input(current,"ISBN-10 o ISBN-13",false);
        AlertDialog dlg=secureDialog().setTitle("Consultar Open Library").setMessage("Se enviará únicamente el ISBN introducido al servicio.").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Buscar",null).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{String isbn=Isbn.canonical(e.getText().toString());if(isbn==null){e.setError("ISBN inválido");return;}dlg.dismiss();try{draft.getJSONObject("fields").put(IDENTIFIER,isbn);editor();lookup(isbn);}catch(Exception ex){error(ex);}}));dlg.show();
    }
    private void lookup(String code){
        task("Consultando Open Library…",()->BookLookup.lookup(code),result->{
            if(result==null){notice("No se encontraron datos. El código permanece en la ficha.");return;}
            StringBuilder details=new StringBuilder();for(Map.Entry<String,String> e:result.fields.entrySet())details.append(e.getKey()).append(": ").append(e.getValue()).append("\n");
            LinearLayout box=col();box.setPadding(d(20),d(8),d(20),d(8));TextView t=new TextView(this);t.setText(details.toString());box.addView(t);
            CheckBox cover=new CheckBox(this);cover.setText("Añadir carátula de Open Library");cover.setChecked(result.hasCover&&draft.optJSONArray("photos").length()==0);cover.setEnabled(result.hasCover&&draft.optJSONArray("photos").length()<12);if(result.hasCover)box.addView(cover);
            secureDialog().setTitle("Información encontrada").setView(box).setNegativeButton("Cancelar",null).setNeutralButton("Reemplazar",(a,b)->applyBook(result,true,cover.isEnabled()&&cover.isChecked())).setPositiveButton("Rellenar vacíos",(a,b)->applyBook(result,false,cover.isEnabled()&&cover.isChecked())).show();
        });
    }
    private void applyBook(BookLookup.Result result,boolean replace,boolean cover){
        try{
            collect();JSONObject f=draft.getJSONObject("fields");
            for(Map.Entry<String,String> e:result.fields.entrySet())if(replace||f.optString(e.getKey()).trim().isEmpty())f.put(e.getKey(),e.getValue());
            editor();
            if(cover&&roomForPhoto())task("Descargando carátula…",()->catalog.photos.store(BookLookup.cover(result.isbn)),ref->{draft.optJSONArray("photos").put(ref);showPhotos();});
        }catch(Exception e){error(e);}
    }
    private void metadata(){
        collect();String cat=draft.optString("category");List<String> providers=new ArrayList<>();
        if(Arrays.asList("CD","Vinilos","Cassettes").contains(cat))providers.addAll(Arrays.asList(MetadataSearch.MUSIC,"Discogs (sitio web)"));
        else providers.addAll(Arrays.asList(MetadataSearch.OL,MetadataSearch.GOOGLE));
        if(!providers.contains(MetadataSearch.MUSIC))providers.add(MetadataSearch.MUSIC);
        if(!providers.contains(MetadataSearch.OL))providers.add(MetadataSearch.OL);
        if(!providers.contains(MetadataSearch.GOOGLE))providers.add(MetadataSearch.GOOGLE);
        if(!providers.contains("Discogs (sitio web)"))providers.add("Discogs (sitio web)");
        choose("Buscar metadatos",providers,this::metadataQuery);
    }
    private void metadataQuery(String provider){
        LinearLayout p=col();p.setPadding(d(18),d(8),d(18),d(8));
        label(p,"Se enviarán únicamente los criterios que confirmes al proveedor "+provider+".",13,muted,false);gap(p,8);
        EditText title=input(Catalog.title(draft),"Título",false),artist=input(Catalog.field(draft,"Autor / artista"),"Autor / artista (opcional)",false);
        String code=Catalog.field(draft,IDENTIFIER);if(code.isEmpty()&&!MetadataSearch.MUSIC.equals(provider))code=Catalog.field(draft,"ISBN-13");
        EditText identifier=input(code,MetadataSearch.MUSIC.equals(provider)||provider.startsWith("Discogs")?"Código de barras (opcional)":"ISBN (opcional)",false);
        label(p,"Título",13,muted,true);p.addView(title);gap(p,8);label(p,"Autor / artista",13,muted,true);p.addView(artist);gap(p,8);label(p,"Código — si se indica, tiene prioridad",13,muted,true);p.addView(identifier);gap(p,8);
        EditText key=input("","Clave API de Google Books",false);key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);if(MetadataSearch.GOOGLE.equals(provider)){label(p,"Clave de tu proyecto de Google Cloud. No se guarda ni exporta.",13,muted,false);p.addView(key);}
        ScrollView scroll=new ScrollView(this);scroll.addView(p);
        AlertDialog dlg=secureDialog().setTitle(provider).setView(scroll).setNegativeButton("Cancelar",null).setPositiveButton("Buscar",null).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
            String t=title.getText().toString().trim(),a=artist.getText().toString().trim(),c=identifier.getText().toString().trim(),k=key.getText().toString().trim();
            if(t.isEmpty()&&c.isEmpty()){title.setError("Indica un título o código");return;}
            if(MetadataSearch.GOOGLE.equals(provider)&&k.isEmpty()){key.setError("Introduce tu clave API");return;}
            dlg.dismiss();
            if(provider.startsWith("Discogs")){try{String q=c.isEmpty()?(t+" "+a).trim():c;startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.discogs.com/search/?type=release&q="+MetadataSearch.encode(q))));notice("Consulta Discogs y registra los datos de tu edición manualmente");}catch(Exception ex){error(ex);}return;}
            task("Buscando en "+provider+"…",()->MetadataSearch.search(provider,t,a,c,k),found->metadataResults(provider,found));
        }));dlg.show();
    }
    private void metadataResults(String provider,List<MetadataSearch.Result> found){
        if(found.isEmpty()){notice("No se encontraron resultados en "+provider);return;}
        String[] labels=new String[found.size()];for(int i=0;i<found.size();i++)labels[i]=found.get(i).description();
        secureDialog().setTitle("Seleccionar resultado · "+provider).setItems(labels,(x,y)->metadataPreview(found.get(y))).setNegativeButton("Cancelar",null).setNeutralButton("Buscar de nuevo",(x,y)->metadataQuery(provider)).show();
    }
    private void metadataPreview(MetadataSearch.Result result){
        LinearLayout p=col();p.setPadding(d(18),d(8),d(18),d(8));label(p,result.provider,13,muted,true);
        if(!result.source.isEmpty()){TextView link=button("Consultar ficha original",false,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(result.source)));}catch(Exception e){error(e);}});p.addView(link);}
        for(Map.Entry<String,String> e:result.fields.entrySet()){String current=Catalog.field(draft,e.getKey());label(p,e.getKey(),12,muted,true);label(p,e.getValue()+(current.isEmpty()||current.equals(e.getValue())?"":"\nActual: "+current),15,text,false);gap(p,7);}
        CheckBox cover=new CheckBox(this);cover.setText("Intentar descargar la carátula de esta edición");cover.setTextColor(text);cover.setEnabled(!result.cover.isEmpty()&&draft.optJSONArray("photos").length()<12);cover.setChecked(cover.isEnabled()&&draft.optJSONArray("photos").length()==0);if(!result.cover.isEmpty())p.addView(cover);
        label(p,"Verifica edición, formato e identificadores. Los datos externos pueden estar incompletos.",13,muted,false);
        ScrollView scroll=new ScrollView(this);scroll.addView(p);
        secureDialog().setTitle("Revisar antes de incorporar").setView(scroll).setNegativeButton("Cancelar",null).setNeutralButton("Reemplazar",(x,y)->applyMetadata(result,true,cover.isEnabled()&&cover.isChecked())).setPositiveButton("Rellenar vacíos",(x,y)->applyMetadata(result,false,cover.isEnabled()&&cover.isChecked())).show();
    }
    private void applyMetadata(MetadataSearch.Result result,boolean replace,boolean cover){
        try{collect();JSONObject fields=draft.getJSONObject("fields");for(Map.Entry<String,String> e:result.fields.entrySet())if(replace||fields.optString(e.getKey()).trim().isEmpty())fields.put(e.getKey(),e.getValue());
            fields.put("Fuente de metadatos",result.provider);if(!result.source.isEmpty())fields.put("Referencia de metadatos",result.source);editor();
            if(cover&&roomForPhoto())task("Descargando carátula…",()->catalog.photos.store(MetadataSearch.cover(result)),ref->{draft.optJSONArray("photos").put(ref);showPhotos();});
        }catch(Exception e){error(e);}
    }
    private void askText(String title,String hint,java.util.function.Consumer<String> next){EditText e=input("",hint,false);AlertDialog dlg=secureDialog().setTitle(title).setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Aceptar",null).create();dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{String s=e.getText().toString().trim();if(s.isEmpty()){e.setError("Escribe un nombre");return;}dlg.dismiss();next.accept(s);}));dlg.show();}
    private void applySecurityWindow(){
        if(appLock!=null&&appLock.enabled())getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    private void checkBackground(){
        if(appLock!=null&&appLock.enabled()&&stoppedAt>=0&&SystemClock.elapsedRealtime()-stoppedAt>=appLock.timeoutSeconds()*1000L)locked=true;
    }
    @Override protected void onStart(){super.onStart();checkBackground();stopped=false;}
    @Override protected void onResume(){super.onResume();checkBackground();stoppedAt=-1;resumed=true;if(locked){if(root!=null)root.setVisibility(View.INVISIBLE);showGate();}else{if(root!=null)root.setVisibility(View.VISIBLE);drainPending();if(screen.equals("lanhost")&&lanHost==null)lanPanel();else if(screen.equals("lan"))scheduleLan();}}
    @Override protected void onPause(){resumed=false;lanHandler.removeCallbacks(lanTick);super.onPause();}
    @Override protected void onStop(){stopLanHost();stopped=true;stoppedAt=SystemClock.elapsedRealtime();if(appLock!=null&&appLock.enabled()){if(root!=null)root.setVisibility(View.INVISIBLE);if(appLock.timeoutSeconds()==0)locked=true;}super.onStop();}
    private void afterUnlock(Runnable r){checkBackground();if(locked||!resumed||catalog==null)pending.add(r);else r.run();}
    private void drainPending(){while(!locked&&resumed&&catalog!=null&&!pending.isEmpty())pending.removeFirst().run();}
    private EditText pinInput(String hint){
        EditText e=input("",hint,false);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_ACTION_DONE);return e;
    }
    private boolean canBiometric(){return androidx.biometric.BiometricManager.from(this).canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG)==androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS;}
    private void makeBiometricPrompt(){
        biometricPrompt=new androidx.biometric.BiometricPrompt(this,androidx.core.content.ContextCompat.getMainExecutor(this),new androidx.biometric.BiometricPrompt.AuthenticationCallback(){
            @Override public void onAuthenticationSucceeded(androidx.biometric.BiometricPrompt.AuthenticationResult result){
                biometricBusy=false;if(!locked||stopped||!appLock.biometric())return;
                try{appLock.biometricSuccess();unlock();}catch(Exception e){if(gateMessage!=null)gateMessage.setText("No se pudo confirmar la biometría. Usa tu PIN.");}
            }
            @Override public void onAuthenticationError(int code,CharSequence message){biometricBusy=false;if(locked&&gateMessage!=null)gateMessage.setText("Usa tu PIN o vuelve a intentar la biometría.");}
            @Override public void onAuthenticationFailed(){if(locked&&gateMessage!=null)gateMessage.setText("Biometría no reconocida; puedes utilizar tu PIN.");}
        });
    }
    private void askBiometric(){
        if(!locked||biometricBusy||pinBusy||!appLock.biometric()||!canBiometric())return;
        try{biometricBusy=true;biometricPrompt.authenticate(new androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle("Desbloquear Katalog").setSubtitle("Confirma tu identidad con la biometría del dispositivo").setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Usar PIN").build());}
        catch(Exception e){biometricBusy=false;if(gateMessage!=null)gateMessage.setText("Biometría no disponible. Usa tu PIN.");}
    }
    private void showGate(){
        if(!locked||!resumed||isFinishing()||isDestroyed()||lockDialog!=null&&lockDialog.isShowing())return;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        lockDialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);lockDialog.setCancelable(false);lockDialog.setCanceledOnTouchOutside(false);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);LinearLayout shell=col();shell.setGravity(Gravity.CENTER);shell.setPadding(d(22),d(32),d(22),d(32));scroll.addView(shell,new ScrollView.LayoutParams(-1,-1));LinearLayout panel=col();panel.setPadding(d(18),d(18),d(18),d(18));
        int width=(int)(getResources().getDisplayMetrics().widthPixels);shell.addView(panel,new LinearLayout.LayoutParams(Math.min(width-d(44),d(410)),-2));panel.setBackground(shape(surface,16));
        label(panel,"katalog",34,green,true);gap(panel,10);label(panel,"Colección bloqueada",21,text,true);gap(panel,8);label(panel,"Introduce tu PIN para continuar.",14,muted,false);gap(panel,12);
        EditText pin=pinInput("PIN de 6–12 dígitos");pin.setBackground(shape(bg,10));panel.addView(pin,new LinearLayout.LayoutParams(-1,-2));gap(panel,8);
        gateMessage=label(panel,"",14,accent,false);
        gateSubmit=button("Desbloquear",true,()->verifyGate(pin));panel.addView(gateSubmit,new LinearLayout.LayoutParams(-1,-2));gap(panel,8);
        pin.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_DONE){verifyGate(pin);return true;}return false;});
        if(appLock.biometric()&&canBiometric())action(panel,"Usar biometría",false,this::askBiometric);
        action(panel,"Salir",false,()->{pin.setText("");finishAndRemoveTask();});label(panel,"Si olvidas el PIN, necesitarás un respaldo externo si no puedes usar biometría.",12,muted,false);
        lockDialog.setContentView(scroll);Window w=lockDialog.getWindow();if(w!=null){w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
        lockDialog.show();if(w!=null)w.setLayout(-1,-1);pin.clearFocus();panel.setFocusableInTouchMode(true);panel.requestFocus();tickGate();
    }
    private void tickGate(){
        gateHandler.removeCallbacks(gateTick);if(!locked||lockDialog==null||!lockDialog.isShowing())return;
        long left=appLock.remaining();gateSubmit.setEnabled(!pinBusy&&!biometricBusy&&left==0);gateSubmit.setAlpha(gateSubmit.isEnabled()?1f:0.55f);
        if(left>0){gateMessage.setText("Demasiados intentos. Espera "+((left+999)/1000)+" s.");gateWaiting=true;}else if(gateWaiting){gateMessage.setText("Puedes volver a intentar.");gateWaiting=false;}
        gateHandler.postDelayed(gateTick,1000);
    }
    private void verifyGate(EditText input){
        if(pinBusy||biometricBusy||!locked||appLock.remaining()>0)return;String pin=input.getText().toString();input.setText("");
        if(!PinCrypto.valid(pin)){gateMessage.setText("El PIN debe tener entre 6 y 12 dígitos.");return;}
        pinBusy=true;gateMessage.setText("Verificando…");tickGate();
        new Thread(()->{boolean ok=false;Exception failure=null;try{ok=appLock.verify(pin);}catch(Exception e){failure=e;}final boolean valid=ok;final Exception err=failure;
            runOnUiThread(()->{pinBusy=false;if(isDestroyed()||isFinishing()||!locked)return;
                if(valid&&!stopped){unlock();return;}if(gateMessage!=null)gateMessage.setText(err!=null?"No se pudo verificar el PIN. Intenta la biometría si está habilitada.":valid?"Desbloquea de nuevo al volver a la aplicación.":"PIN incorrecto.");tickGate();});
        },"katalog-pin").start();
    }
    private void unlock(){
        if(stopped)return;locked=false;pinBusy=false;biometricBusy=false;gateWaiting=false;gateHandler.removeCallbacks(gateTick);
        if(lockDialog!=null){lockDialog.dismiss();lockDialog=null;}gateMessage=null;gateSubmit=null;stoppedAt=-1;applySecurityWindow();
        if(catalog==null){Bundle b=initialState;initialState=null;initializeCatalog(b);}
        if(root!=null)root.setVisibility(View.VISIBLE);drainPending();if(screen.equals("lanhost")&&lanHost==null)lanPanel();else if(screen.equals("lan"))scheduleLan();
    }
    private void lockNow(){stopLanHost();lanHandler.removeCallbacks(lanTick);if(!appLock.enabled()){notice("Activa el PIN primero");return;}locked=true;if(root!=null)root.setVisibility(View.INVISIBLE);showGate();}
    private void confirmPin(String title,Runnable confirmed){
        if(appLock.remaining()>0){notice("Espera "+((appLock.remaining()+999)/1000)+" s para volver a intentar.");return;}
        EditText e=pinInput("PIN actual");AlertDialog dlg=secureDialog().setTitle(title).setMessage("Confirma tu PIN actual").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",null).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{String pin=e.getText().toString();if(!PinCrypto.valid(pin)){e.setError("PIN de 6–12 dígitos");return;}e.setText("");dlg.dismiss();
            task("Verificando PIN…",()->appLock.verify(pin),ok->{if(ok)confirmed.run();else notice(appLock.remaining()>0?"Espera "+((appLock.remaining()+999)/1000)+" s antes de reintentar.":"PIN incorrecto");});
        }));dlg.show();if(dlg.getWindow()!=null)dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    private void newPin(){
        LinearLayout p=col();p.setPadding(d(16),d(6),d(16),d(6));EditText a=pinInput("Nuevo PIN de 6–12 dígitos"),b=pinInput("Repetir PIN");p.addView(a);gap(p,8);p.addView(b);
        AlertDialog dlg=secureDialog().setTitle(appLock.enabled()?"Cambiar PIN":"Activar protección").setMessage("El PIN es local y no existe recuperación por correo. Conserva un respaldo fuera de la app.").setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{String pin=a.getText().toString();if(!PinCrypto.valid(pin)){a.setError("Usa de 6 a 12 dígitos");return;}if(!pin.equals(b.getText().toString())){b.setError("Los PIN no coinciden");return;}a.setText("");b.setText("");dlg.dismiss();
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            task("Configurando protección…",()->{appLock.setPin(pin);return true;},ok->{applySecurityWindow();security();notice("PIN guardado");});
        }));dlg.show();if(dlg.getWindow()!=null)dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    private void security(){
        screen="security";base();heading("Seguridad","Protección local de acceso",this::manage);LinearLayout p=scrolling();
        label(p,appLock.enabled()?"PIN activo":"PIN desactivado",22,appLock.enabled()?green:muted,true);gap(p,8);
        label(p,"El bloqueo oculta tu colección, protege la pantalla y limita los intentos. No cifra la base de datos ni los respaldos.",14,muted,false);gap(p,12);
        if(!appLock.enabled()){action(p,"Activar PIN",true,this::newPin);label(p,"La huella o biometría se puede habilitar después de establecer un PIN.",14,muted,false);return;}
        action(p,"Bloquear ahora",true,this::lockNow);
        action(p,"Cambiar PIN",false,()->confirmPin("Cambiar PIN",this::newPin));
        action(p,appLock.biometric()?"Biometría: activada":"Biometría: desactivada",false,()->confirmPin("Cambiar biometría",()->{
            try{if(!appLock.biometric()&&!canBiometric()){notice("No hay biometría fuerte disponible o registrada en Android.");return;}
                if(appLock.biometric()){appLock.biometric(false);security();}
                else secureDialog().setTitle("Activar biometría").setMessage("Podrá entrar cualquier persona cuya biometría fuerte esté registrada en este dispositivo. Tu PIN seguirá siendo la alternativa.").setNegativeButton("Cancelar",null).setPositiveButton("Activar",(x,y)->{try{appLock.biometric(true);security();}catch(Exception e){error(e);}}).show();
            }catch(Exception e){error(e);}
        }));
        String timeout=appLock.timeoutSeconds()==0?"Inmediato":appLock.timeoutSeconds()==30?"30 segundos":appLock.timeoutSeconds()==60?"1 minuto":"5 minutos";
        action(p,"Bloqueo al volver: "+timeout,false,()->confirmPin("Cambiar tiempo",()->choose("Tras salir de la app",Arrays.asList("Inmediato","30 segundos","1 minuto","5 minutos"),v->{try{appLock.timeoutSeconds(v.equals("Inmediato")?0:v.equals("30 segundos")?30:v.equals("1 minuto")?60:300);security();}catch(Exception e){error(e);}})));
        action(p,"Desactivar protección",false,()->confirmPin("Desactivar protección",()->secureDialog().setTitle("¿Desactivar PIN y biometría?").setMessage("Las fichas y fotos no se eliminarán. La aplicación volverá a abrir sin bloqueo.").setNegativeButton("Cancelar",null).setPositiveButton("Desactivar",(a,b)->{try{appLock.disable();applySecurityWindow();security();}catch(Exception e){error(e);}}).show()));
        label(p,"No elimines ni reinstales la aplicación sin exportar primero un respaldo completo.",13,muted,false);
    }
    private void openWeb(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){error(e);}}
    private String version(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "1.1.0";}}
    private String installedSigner(){
        try{
            android.content.pm.PackageManager pm=getPackageManager();android.content.pm.Signature[] signatures;
            if(Build.VERSION.SDK_INT>=28){android.content.pm.PackageInfo info=pm.getPackageInfo(getPackageName(),android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);if(info.signingInfo==null)return "No disponible";signatures=info.signingInfo.getApkContentsSigners();}
            else signatures=pm.getPackageInfo(getPackageName(),android.content.pm.PackageManager.GET_SIGNATURES).signatures;
            if(signatures==null||signatures.length!=1)return "No disponible";
            return SyncEngine.sha(signatures[0].toByteArray());
        }catch(Exception e){return "No disponible";}
    }
    private void updateCheck(){
        task("Consultando GitHub…",()->UpdateChecker.check(version()),r->{
            screen="updates";base();heading("Actualizaciones","Versión instalada: "+r.installed,this::manage);LinearLayout p=scrolling();boolean newer=false;
            label(p,"Huella SHA-256 de la firma instalada",14,muted,true);TextView signer=label(p,installedSigner(),13,text,false);signer.setTextIsSelectable(true);gap(p,10);
            if(r.release!=null){boolean update=r.release.version.compareTo(r.installed)>0;newer|=update;label(p,"Distribución firmada: "+r.release.version,19,update?green:text,true);label(p,update?"Hay una versión publicada más reciente.":"No es más reciente que tu versión instalada.",14,muted,false);if(update)action(p,"Descargar APK firmado",true,()->openWeb(UpdateChecker.apkUrl(r.release)));action(p,"Abrir lanzamiento",false,()->openWeb(r.release.url));}
            else{label(p,"Sin lanzamiento firmado detectado",17,text,true);action(p,"Ver Releases",false,()->openWeb(UpdateChecker.RELEASES));}
            if(r.debug!=null){boolean update=r.debug.version.compareTo(r.installed)>0;newer|=update;gap(p,10);label(p,"Compilación de prueba: "+r.debug.version,19,update?accent:text,true);label(p,"APK de depuración. Puede tener una firma diferente y los artefactos caducan.",14,muted,false);action(p,"Abrir compilación",false,()->openWeb(r.debug.url));}
            else action(p,"Ver GitHub Actions",false,()->openWeb(UpdateChecker.ACTIONS));
            if(!newer&&r.warning.isEmpty()&&(r.release!=null||r.debug!=null))label(p,"No se detectó una versión más reciente.",15,green,true);else if(!r.warning.isEmpty())label(p,r.warning,14,accent,false);
            gap(p,10);label(p,"Cierra la app y abre el APK descargado. Android solo permitirá actualizar con la misma firma y una versión compatible. No desinstales por un error de firma: conserva el respaldo. Las compilaciones debug no son actualizaciones de distribución.",14,muted,false);
            action(p,"Volver a comprobar",false,this::updateCheck);
        });
    }
    private void manage(){
        leaveLan();screen="manage";base();heading("Administrar","Categorías, respaldo y seguridad",this::home);LinearLayout p=scrolling();
        pair(p,"Seguridad",this::security,"Buscar actualizaciones",this::updateCheck);
        action(p,"+  Crear tipo de objeto",true,()->newType(false));
        action(p,"Goodreads · importar, comparar y exportar",false,this::goodreadsPanel);
        for(String cat:catalog.categories()){JSONArray f=catalog.cats().optJSONArray(cat);action(p,cat+" · "+f.length()+" campos",false,()->fieldSettings(cat));}
        gap(p,12);label(p,"Datos y respaldos",20,text,true);gap(p,8);
        action(p,"Importar colección",true,this::importFile);
        action(p,"Sincronización por red local",true,this::lanPanel);
        pair(p,"Exportar para sincronizar",()->exportFile(EXPORT_KATALOG),"Sincronizar archivo",this::syncFile);
        action(p,"Respaldo completo .katalog",false,()->exportFile(EXPORT_KATALOG));
        action(p,"Respaldo completo ZIP",false,()->exportFile(EXPORT_ZIP));
        action(p,"Exportar JSON completo",false,()->exportFile(EXPORT_JSON));
        pair(p,"CSV con fotos",()->exportFile(EXPORT_CSV),"CSV solo datos",()->exportFile(EXPORT_CSV_DATA));
        label(p,"Para colecciones grandes utiliza .katalog o ZIP: contienen categorías, fichas y fotografías independientes. CSV y JSON anteriores siguen siendo compatibles.",13,muted,false);
        gap(p,10);action(p,"Ver actualizaciones en GitHub",false,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/VanLinux/katalog/releases")));}catch(Exception e){error(e);}});
        label(p,"Almacenamiento de fotografías: "+String.format(Locale.ROOT,"%.1f MiB",catalog.photos.size()/1048576.0),14,muted,false);
        action(p,"Limpiar fotografías sin uso",false,()->secureDialog().setTitle("Liberar almacenamiento").setMessage("Solo se eliminarán archivos que no pertenezcan a registros guardados.").setNegativeButton("Cancelar",null).setPositiveButton("Limpiar",(a,b)->{int n=catalog.cleanupPhotos();manage();notice(n+" archivos sin uso eliminados");}).show());
        label(p,"Katalog 1.1.0",13,muted,false);
    }
    private void goodreadsPanel(){
        screen="goodreads";base();heading("Goodreads","Intercambio de CSV · sin cuenta vinculada",this::manage);LinearLayout p=scrolling();
        label(p,"Descarga tu biblioteca de Goodreads para comparar, importar o exportar solo los libros que faltan allí. No se envían datos automáticamente.",14,muted,false);gap(p,8);
        action(p,"Abrir importación / exportación de Goodreads",true,()->openWeb(Goodreads.URL));
        action(p,"Comparar o importar CSV de Goodreads",false,()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,GOODREADS_IMPORT);});
        action(p,"Exportar todos los libros con ISBN",false,()->prepareGoodreads(catalog.list()));
    }
    private void prepareGoodreads(List<JSONObject> items){
        Goodreads.Export out=Goodreads.export(items);
        if(out.count==0){notice("No hay libros con ISBN válido para exportar.");return;}
        secureDialog().setTitle("Exportar hacia Goodreads").setMessage(out.count+" libros · "+out.excluded+" sin ISBN · "+out.duplicates+" ejemplares repetidos o vinculados.\nEl archivo no se sube automáticamente.").setNegativeButton("Cancelar",null).setPositiveButton("Guardar CSV",(a,b)->{pendingGoodreadsExport=out;exportFile(GOODREADS_EXPORT);}).show();
    }
    private void reviewGoodreads(Goodreads.Comparison c){
        final String previous=catalog.data.toString();screen="goodreads";base();heading("Comparación Goodreads",c.summary(),this::goodreadsPanel);LinearLayout p=scrolling();
        action(p,"Exportar solo los que faltan en Goodreads",true,()->prepareGoodreads(c.localOnly));
        action(p,"Importar nuevos y rellenar campos vacíos",false,()->applyGoodreads(c,previous,false));
        action(p,"Importar y actualizar seguimiento de lectura",false,()->applyGoodreads(c,previous,true));
        label(p,"Las coincidencias dudosas no se importan automáticamente. Los ejemplares no registrados como propios se marcan Sin confirmar o Deseado. No se elimina ninguna ficha.",13,muted,false);
        int shown=0;label(p,"Solo en Goodreads",18,accent,true);for(JSONObject o:c.additions){if(shown++>=60)break;label(p,Catalog.title(o)+" · "+Catalog.field(o,"Autor / artista"),14,text,false);}
        shown=0;label(p,"Por revisar",18,accent,true);for(JSONObject o:c.ambiguous){if(shown++>=60)break;label(p,Catalog.title(o)+" · "+Goodreads.isbn(o),14,text,false);}
        shown=0;label(p,"Solo en Katalog",18,accent,true);for(JSONObject o:c.localOnly){if(shown++>=60)break;label(p,Catalog.title(o),14,text,false);}
    }
    private void applyGoodreads(Goodreads.Comparison c,String previous,boolean update){
        secureDialog().setTitle("Confirmar importación").setMessage(c.summary()+"\n"+(update?"Se actualizarán los datos de lectura coincidentes; los demás campos solo se completan si están vacíos.":"Se agregarán libros nuevos y se completarán campos vacíos; no se reemplazarán tus datos.")+"\nLas carátulas se mantienen.").setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(a,b)->task("Importando Goodreads…",()->{List<JSONObject> changes=Goodreads.changes(c,update);catalog.applyGoodreads(changes,previous);return changes.size();},n->{goodreadsPanel();notice(n+" fichas guardadas");})).show();
    }
    private void linkDraft(){
        collect();List<JSONObject> options=new ArrayList<>();List<String> labels=new ArrayList<>();labels.add("Sin vínculo");
        for(JSONObject o:catalog.list())if(CollectionTypes.readable(o)&&!o.optString("id").equals(draft.optString("id"))){options.add(o);labels.add(Catalog.title(o)+" · "+o.optString("category")+" · "+Goodreads.isbn(o));}
        secureDialog().setTitle("Ejemplar de la misma obra").setItems(labels.toArray(new String[0]),(dlg,i)->{try{draft.getJSONObject("fields").put(CollectionTypes.LINK,i==0?"":CollectionTypes.group(options.get(i-1)));editor();}catch(Exception e){error(e);}}).setNegativeButton("Cancelar",null).show();
    }
    private void pickDigitalFile(){collect();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,DIGITAL_FILE);}
    private void openDigital(String file){try{Uri uri=Uri.parse(file);if(!"content".equals(uri.getScheme())||getContentResolver().getPersistedUriPermissions().stream().noneMatch(p->p.isReadPermission()&&p.getUri().equals(uri)))throw new IOException("Vuelve a vincular el archivo en este dispositivo.");Intent i=new Intent(Intent.ACTION_VIEW);String mime=getContentResolver().getType(uri);i.setDataAndType(uri,mime==null?"application/octet-stream":mime);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){error(e);}}
    private void openSafeLink(String link){try{Uri uri=Uri.parse(link);if(!Arrays.asList("http","https").contains(uri.getScheme())||uri.getHost()==null)throw new IOException("Solo se permiten enlaces HTTP(S).");openWeb(link);}catch(Exception e){error(e);}}
    private void readingDialog(JSONObject item){
        LinearLayout p=col();p.setPadding(d(16),d(8),d(16),d(8));Spinner state=spinner(Arrays.asList(CollectionTypes.READING),CatalogFilter.reading(item));label(p,"Estado de lectura",14,muted,true);p.addView(state);
        String[] fields={CollectionTypes.PROGRESS,CollectionTypes.PAGES,"Calificación",CollectionTypes.START,CollectionTypes.END,CollectionTypes.REVIEW};List<EditText> edits=new ArrayList<>();for(String k:fields){label(p,k+(k.equals("Calificación")?" (1–5)":" (opcional)"),13,muted,true);EditText e=input(Catalog.field(item,k),k,k.equals(CollectionTypes.REVIEW));p.addView(e);edits.add(e);}ScrollView scroll=new ScrollView(this);scroll.addView(p);
        AlertDialog dlg=secureDialog().setTitle("Seguimiento de lectura").setView(scroll).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create();
        dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{try{JSONObject n=Catalog.copy(item),f=n.getJSONObject("fields");String selected=state.getSelectedItem().toString();f.put("Estado de lectura",selected);for(int i=0;i<fields.length;i++)f.put(fields[i],value(edits.get(i)));String stars=f.optString("Calificación");if(!stars.isEmpty()&&!stars.matches("[1-5]"))throw new IOException("Calificación entre 1 y 5");if(selected.equals("Terminado"))f.put(CollectionTypes.PROGRESS,"100");else if(selected.equals("Pendiente"))f.put(CollectionTypes.PROGRESS,"0");CollectionTypes.validateReading(n);catalog.save(n);dlg.dismiss();detail(n);}catch(Exception e){error(e);}}));dlg.show();
    }
    private void detail(JSONObject item){
        screen="detail";draft=null;base();heading(Catalog.title(item),item.optString("category")+" · "+Catalog.field(item,"Estado"),this::home);LinearLayout p=scrolling();
        ImageView image=cover(item);image.setScaleType(ImageView.ScaleType.FIT_CENTER);p.addView(image,new LinearLayout.LayoutParams(-1,d(220)));gap(p,10);
        action(p,"Editar ficha",true,()->open(item));
        if(CollectorTools.borrowed(item))action(p,"Registrar devolución",true,()->secureDialog().setTitle("Confirmar devolución").setMessage(Catalog.title(item)).setNegativeButton("Cancelar",null).setPositiveButton("Devolver",(a,b)->change(item,n->CollectorTools.returned(n))).show());
        else if(CollectorTools.owned(item))action(p,"Registrar préstamo",false,()->twoInputs("Préstamo","Persona","","Devolución prevista (AAAA-MM-DD, opcional)","",(person,due)->change(item,n->CollectorTools.loan(n,person,due))));
        if(CollectorTools.readable(item)){
            action(p,"Actualizar lectura",false,()->readingDialog(item));
            List<JSONObject> related=CollectionTypes.related(item,catalog.list());if(!related.isEmpty()){label(p,"Otros ejemplares de esta obra",15,accent,true);for(JSONObject o:related)action(p,Catalog.title(o)+" · "+o.optString("category"),false,()->detail(o));}
        }
        String localFile=Catalog.field(item,CollectionTypes.FILE),web=Catalog.field(item,CollectionTypes.EXTERNAL);
        if(!localFile.isEmpty())action(p,"Abrir archivo digital",false,()->openDigital(localFile));
        if(!web.isEmpty())action(p,"Abrir enlace digital",false,()->openSafeLink(web));
        String gr=Goodreads.id(item);if(!gr.isEmpty())action(p,"Ver en Goodreads",false,()->openWeb("https://www.goodreads.com/book/show/"+gr));
        if(Arrays.asList("Deseado","Reservado").contains(Catalog.field(item,"Estado")))action(p,"Prioridad de adquisición",false,()->choose("Prioridad",Arrays.asList("Alta","Media","Baja"),s->change(item,n->n.getJSONObject("fields").put(CollectorTools.PRIORITY,s))));
        action(p,"Registrar valoración",false,()->twoInputs("Valoración","Importe",Catalog.field(item,"Valor estimado"),"Moneda (ISO)",Catalog.field(item,"Moneda").isEmpty()?"MXN":Catalog.field(item,"Moneda"),(v,m)->change(item,n->CollectorTools.valuation(n,v,m.toUpperCase(Locale.ROOT)))));
        JSONObject f=item.optJSONObject("fields");Iterator<String> keys=f.keys();while(keys.hasNext()){String k=keys.next(),v=f.optString(k);if(!CollectorTools.hidden(k)&&!k.equals(CollectionTypes.LINK)&&!v.isEmpty()){label(p,k,12,muted,true);label(p,v,16,text,false);gap(p,8);}}
        for(String k:Arrays.asList(CollectorTools.LOANS,CollectorTools.VALUES)){try{JSONArray a=CollectorTools.history(item,k);if(a.length()==0)continue;label(p,k,20,accent,true);for(int i=a.length()-1;i>=0;i--){JSONObject h=a.getJSONObject(i);if(k.equals(CollectorTools.LOANS))label(p,h.optString("persona")+" · "+h.optString("inicio")+" → "+h.optString("devolución","En préstamo")+(h.optString("prevista").isEmpty()?"":" · prevista "+h.optString("prevista")),14,text,false);else label(p,h.optString("fecha")+" · "+h.optString("valor")+" "+h.optString("moneda"),14,text,false);gap(p,6);}}catch(Exception e){label(p,"No se pudo interpretar "+k,13,muted,false);}}
    }
    private interface ItemChange{void apply(JSONObject item)throws Exception;}
    private void change(JSONObject item,ItemChange operation){try{JSONObject n=Catalog.copy(item);operation.apply(n);catalog.save(n);detail(n);notice("Ficha actualizada");}catch(Exception e){error(e);}}
    private void twoInputs(String title,String hint1,String v1,String hint2,String v2,java.util.function.BiConsumer<String,String> submit){
        LinearLayout p=col();p.setPadding(d(15),d(8),d(15),d(8));EditText a=input(v1,hint1,false),b=input(v2,hint2,false);label(p,hint1,13,muted,true);p.addView(a);gap(p,9);label(p,hint2,13,muted,true);p.addView(b);
        secureDialog().setTitle(title).setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(x,y)->submit.accept(a.getText().toString().trim(),b.getText().toString().trim())).show();
    }
    private void collections(){
        screen="collections";base();heading("Colecciones","Vistas dinámicas de tus fichas",this::home);LinearLayout p=scrolling();List<JSONObject> all=catalog.list();
        collectionLink(p,"Lista de deseos",all,o->Arrays.asList("Deseado","Reservado").contains(Catalog.field(o,"Estado")));
        collectionLink(p,"Préstamos activos",all,CollectorTools::borrowed);
        collectionLink(p,"Lectura pendiente / en progreso",all,o->CollectorTools.readable(o)&&CollectorTools.owned(o)&&!Arrays.asList("Terminado","Leído").contains(Catalog.field(o,"Estado de lectura")));
        collectionLink(p,"Sin carátula",all,o->o.optJSONArray("photos").length()==0);
        collectionLink(p,"Favoritos (etiqueta favorito)",all,o->Arrays.asList(Catalog.field(o,"Etiquetas").toLowerCase(Locale.ROOT).split("[,; ]+")).contains("favorito"));
        label(p,"Series y tomos",22,accent,true);gap(p,8);
        for(CollectorTools.Series s:CollectorTools.series(all)){action(p,s.name+" · "+s.category+(s.edition.isEmpty()?"":" · "+s.edition)+"\n"+s.summary(),false,()->collectionList(s.name,s.items));}
        if(CollectorTools.series(all).isEmpty())label(p,"Completa Serie, Número / tomo y Total de tomos en las fichas.",14,muted,false);
    }
    private void collectionLink(LinearLayout p,String title,List<JSONObject> all,java.util.function.Predicate<JSONObject> test){List<JSONObject> selected=new ArrayList<>();for(JSONObject o:all)if(test.test(o))selected.add(o);if(title.equals("Lista de deseos"))selected.sort(Comparator.comparingInt(o->{String val=Catalog.field(o,CollectorTools.PRIORITY);return "Alta".equals(val)?0:"Media".equals(val)?1:"Baja".equals(val)?2:3;}));action(p,title+" · "+selected.size(),false,()->collectionList(title,selected));}
    private void collectionList(String title,List<JSONObject> items){screen="collectionList";base();heading(title,items.size()+" fichas",this::collections);LinearLayout p=scrolling();for(JSONObject o:items){String extra=Catalog.field(o,"Número / tomo");String pri=Catalog.field(o,CollectorTools.PRIORITY);String person=Catalog.field(o,"Prestado a");action(p,Catalog.title(o)+(extra.isEmpty()?"":" · #"+extra)+(pri.isEmpty()?"":" · "+pri)+(person.isEmpty()?"":" · "+person),false,()->detail(o));}}
    private void batch(){
        List<JSONObject> all=filtered();if(all.isEmpty()){notice("No hay fichas en el filtro actual");return;}screen="batch";base();heading("Edición masiva","Selecciona fichas del filtro actual",this::home);LinearLayout p=scrolling();Set<String> ids=new LinkedHashSet<>();List<CheckBox> checks=new ArrayList<>();
        pair(p,"Seleccionar todas",()->{for(CheckBox b:checks)b.setChecked(true);},"Quitar selección",()->{for(CheckBox b:checks)b.setChecked(false);});
        for(JSONObject o:all){CheckBox box=new CheckBox(this);box.setText(Catalog.title(o)+" · "+o.optString("category"));box.setTextColor(text);box.setOnCheckedChangeListener((b,on)->{if(on)ids.add(o.optString("id"));else ids.remove(o.optString("id"));});p.addView(box);checks.add(box);}
        action(root,"Cambiar campo seleccionado",true,()->{if(ids.isEmpty()){notice("Selecciona al menos una ficha");return;}choose("Campo a cambiar",Arrays.asList("Ubicación","Etiquetas","Conservación","Género","Idioma","Lugar de compra"),k->twoInputs("Editar "+ids.size()+" fichas","Nuevo valor de "+k,"","Escribe CONFIRMAR para aplicar","",(v,confirm)->{if(!confirm.equals("CONFIRMAR")){notice("No se aplicaron cambios");return;}try{catalog.updateMany(ids,k,v);home();notice(ids.size()+" fichas actualizadas");}catch(Exception e){error(e);}}));});
    }
    private void fieldSettings(String cat){
        screen="fieldSettings";base();heading(cat,"Campos especializados · orden y validación",this::manage);LinearLayout p=scrolling();JSONArray a=catalog.cats().optJSONArray(cat);
        for(int i=0;i<a.length();i++){final int index=i;String k=a.optString(i);JSONObject r=FieldRules.rule(catalog.data,cat,k);label(p,k+" · "+r.optString("type","Texto")+(r.optBoolean("required")?" *":""),17,text,true);pair(p,"↑ Subir",()->moveField(cat,index,-1),"↓ Bajar",()->moveField(cat,index,1));action(p,"Configurar "+k,false,()->ruleDialog(cat,k));}
        action(p,"+ Campo especializado",true,()->askText("Nuevo campo","Nombre",k->{try{if(CollectorTools.hidden(k))throw new IOException("Nombre reservado");catalog.category(cat,k);fieldSettings(cat);}catch(Exception e){error(e);}}));
    }
    private void moveField(String cat,int index,int direction){try{catalog.reorder(cat,index,direction);fieldSettings(cat);}catch(Exception e){error(e);}}
    private void ruleDialog(String cat,String field){
        JSONObject old=FieldRules.rule(catalog.data,cat,field);LinearLayout p=col();p.setPadding(d(14),d(8),d(14),d(8));Spinner type=spinner(Arrays.asList(FieldRules.TYPES),old.optString("type","Texto"));p.addView(type);CheckBox req=new CheckBox(this);req.setText("Obligatorio");req.setTextColor(text);req.setChecked(old.optBoolean("required"));p.addView(req);List<String> opts=new ArrayList<>();JSONArray a=old.optJSONArray("options");if(a!=null)for(int i=0;i<a.length();i++)opts.add(a.optString(i));EditText values=input(String.join(", ",opts),"Opciones para Lista, separadas por comas",true);p.addView(values);EditText def=input(old.optString("default"),"Valor predeterminado (opcional)",false);p.addView(def);
        secureDialog().setTitle(field).setView(p).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(x,y)->{try{JSONObject rule=new JSONObject().put("type",type.getSelectedItem().toString()).put("required",req.isChecked()).put("default",value(def));JSONArray ar=new JSONArray();for(String v:values.getText().toString().split(","))if(!v.trim().isEmpty())ar.put(v.trim());rule.put("options",ar);catalog.configure(cat,field,rule);fieldSettings(cat);}catch(Exception ex){error(ex);}}).show();
    }
    private void typeInput(EditText e,JSONObject r){
        switch(r.optString("type")){
            case "Calificación":case "Número":e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);break;
            case "Fecha ISO":e.setHint("AAAA-MM-DD");break;
            case "URL":e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);break;
            case "Sí / No":case "Lista":List<String> options=new ArrayList<>();if(!r.optBoolean("required"))options.add("— Sin valor —");if(r.optString("type").equals("Sí / No"))options.addAll(Arrays.asList("Sí","No"));else{JSONArray a=r.optJSONArray("options");if(a!=null)for(int i=0;i<a.length();i++)options.add(a.optString(i));}e.setFocusable(false);e.setOnClickListener(v->choose("Elegir opción",options,s->e.setText(s.equals("— Sin valor —")?"":s)));break;
        }
    }
    private LanSync.Profiles lanProfiles()throws Exception{return new LanSync.Profiles(getSharedPreferences("lan-private",MODE_PRIVATE).getString("profiles","{}"));}
    private void saveLan(LanSync.Profiles profiles)throws IOException{if(!getSharedPreferences("lan-private",MODE_PRIVATE).edit().putString("profiles",profiles.json()).commit())throw new IOException("No se pudo guardar la vinculación");}
    private void stopLanHost(){lanGeneration++;if(lanHost!=null){lanHost.close();lanHost=null;}}
    private void leaveLan(){stopLanHost();lanAuto=null;lanHandler.removeCallbacks(lanTick);if(lanPending!=null&&!busy){lanPending.close();lanPending=null;}}
    private void scheduleLan(){lanHandler.removeCallbacks(lanTick);if(lanAuto!=null&&resumed&&!locked)lanHandler.postDelayed(lanTick,120000);}
    private void lanPanel(){
        stopLanHost();screen="lan";base();heading("Red local","Conecta dos dispositivos en la misma red",this::manage);LinearLayout p=scrolling();
        label(p,"Inicia un anfitrión en uno de los dispositivos. Vincula el otro mediante QR o código, y sincroniza desde él. Mantén ambos paneles abiertos.",14,muted,false);gap(p,10);
        try{
            LanSync.Profiles profiles=lanProfiles();
            if(profiles.last()>0)label(p,"Último intercambio local: "+java.text.DateFormat.getDateTimeInstance().format(new Date(profiles.last())),14,green,false);
            label(p,"Ofrecer mi catálogo",19,text,true);gap(p,6);
            action(p,"+ Nuevo dispositivo autorizado",true,()->askText("Autorizar otro dispositivo","Ej. Computadora",n->{try{LanSync.Profiles pr=lanProfiles();pr.addHost(n);saveLan(pr);lanHostOptions(n);}catch(Exception e){error(e);}}));
            for(String n:profiles.names(true)){label(p,n,15,text,true);pair(p,"Iniciar anfitrión",()->lanHostOptions(n),"Revocar",()->forgetLan(n,true));}
            gap(p,12);label(p,"Conectarme a otro catálogo",19,text,true);gap(p,6);
            pair(p,"Escanear QR",()->{lanAuto=null;lanScanning=true;new IntentIntegrator(this).setDesiredBarcodeFormats(Collections.singletonList("QR_CODE")).setPrompt("Escanea el QR de Katalog").setBeepEnabled(false).setOrientationLocked(false).initiateScan();},"Pegar código",()->saveLanLink("",null));
            for(String n:profiles.names(false)){
                label(p,n+" · "+profiles.client(n).endpoint(),15,text,true);
                pair(p,"Sincronizar ahora",()->{lanAuto=null;lanPull(n,false);},n.equals(lanAuto)?"Detener auto":"Auto cada 2 min",()->{if(n.equals(lanAuto)){lanAuto=null;lanPanel();}else{lanAuto=n;lanPanel();lanPull(n,true);}});
                pair(p,"Actualizar código",()->saveLanLink("",n),"Desvincular",()->forgetLan(n,false));
            }
            if(lanAuto!=null)label(p,"Automático activo: "+lanAuto+" · solo mientras esta pantalla esté abierta y desbloqueada. Borrados y conflictos siempre se revisan.",13,green,false);
        }catch(Exception e){error(e);}
        gap(p,8);label(p,"El código es una clave privada. No lo compartas fuera de tus dispositivos. No se necesita cuenta, nube ni abrir puertos del router.",13,muted,false);scheduleLan();
    }
    private void forgetLan(String label,boolean host){
        secureDialog().setTitle(host?"Revocar autorización":"Desvincular dispositivo").setMessage("Se quitará la clave guardada. No se eliminará ninguna ficha.").setNegativeButton("Cancelar",null).setPositiveButton("Quitar",(a,b)->{try{LanSync.Profiles p=lanProfiles();p.remove(host,label);saveLan(p);if(label.equals(lanAuto))lanAuto=null;lanPanel();}catch(Exception e){error(e);}}).show();
    }
    private void saveLanLink(String scanned,String existing){
        LinearLayout form=col();form.setPadding(d(14),d(5),d(14),d(5));EditText name=input(existing==null?"":existing,"Nombre del dispositivo",false),code=input(scanned,"Pega el código katalog-lan://…",true);form.addView(name);gap(form,8);form.addView(code);if(existing!=null)name.setEnabled(false);
        AlertDialog dialog=secureDialog().setTitle("Vincular anfitrión").setView(form).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",null).create();dialog.setOnShowListener(v->{if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{try{LanSync.Peer peer=LanSync.Peer.parse(code.getText().toString());LanSync.Profiles pr=lanProfiles();pr.saveClient(name.getText().toString(),peer);saveLan(pr);dialog.dismiss();lanPanel();}catch(Exception e){code.setError(e.getMessage());}});});dialog.show();
    }
    private void lanHostOptions(String name){
        try{List<String> ips=LanSync.addresses();if(ips.isEmpty()){notice("No se detectó una IPv4 privada. Conecta el dispositivo a Wi-Fi.");return;}
            choose("Dirección de red local",ips,address->secureDialog().setTitle("Recepción de cambios").setMessage("Puedes revisar cada propuesta, o aceptar automáticamente altas y actualizaciones sin conflictos ni borrados mientras el anfitrión esté abierto.").setNegativeButton("Cancelar",null).setNeutralButton("Revisar todo",(a,b)->startLanHost(name,address,false)).setPositiveButton("Aceptar cambios seguros",(a,b)->startLanHost(name,address,true)).show());
        }catch(Exception e){error(e);}
    }
    private void startLanHost(String name,String address,boolean auto){
        stopLanHost();lanAuto=null;lanHandler.removeCallbacks(lanTick);final int generation=lanGeneration;
        try{LanSync.Peer peer=new LanSync.Peer(address,LanSync.PORT,lanProfiles().hostKey(name));
            task("Abriendo anfitrión…",()->new LanSync.Host(peer,catalog.data,getCacheDir(),catalog.photos::raw,
                received->runOnUiThread(()->{
                    if(generation!=lanGeneration||!resumed||locked||!screen.equals("lanhost")||isDestroyed()){received.close();return;}
                    stopLanHost();try{SyncSource source=new SyncSource();source.received=received;source.manifest=received.manifest;source.plan=SyncEngine.plan(catalog.data,source.manifest.catalog);source.hostLabel=name;source.hostAddress=address;source.hostAuto=auto;lanPending=source;handleLanSource(source,auto);}catch(Exception e){received.close();error(e);lanPanel();}
                }),message->runOnUiThread(()->{if(generation==lanGeneration&&resumed)notice(message);})),host->{
                    if(generation!=lanGeneration||!resumed||locked){host.close();lanPanel();return;}lanHost=host;
                    screen="lanhost";base();heading("Anfitrión activo",peer.endpoint(),this::lanPanel);LinearLayout p=scrolling();
                    label(p,"Dispositivo autorizado: "+name,19,green,true);label(p,"Escanea el QR desde el otro Katalog. La clave permite consultar y ofrecer cambios al catálogo mientras esta pantalla esté abierta.",14,muted,false);
                    try{com.google.zxing.common.BitMatrix m=new com.google.zxing.MultiFormatWriter().encode(peer.invite(),com.google.zxing.BarcodeFormat.QR_CODE,440,440);Bitmap qr=Bitmap.createBitmap(440,440,Bitmap.Config.ARGB_8888);int[] pixels=new int[440*440];for(int y=0;y<440;y++)for(int x=0;x<440;x++)pixels[y*440+x]=m.get(x,y)?Color.BLACK:Color.WHITE;qr.setPixels(pixels,0,440,0,0,440,440);ImageView img=new ImageView(this);img.setImageBitmap(qr);img.setAdjustViewBounds(true);img.setScaleType(ImageView.ScaleType.FIT_CENTER);p.addView(img,new LinearLayout.LayoutParams(-1,d(250)));}catch(Exception e){label(p,"QR no disponible; utiliza el código.",14,accent,false);}
                    action(p,"Copiar código privado",false,()->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=ClipData.newPlainText("Katalog LAN",peer.invite());if(Build.VERSION.SDK_INT>=33){PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(extras);}clipboard.setPrimaryClip(clip);notice("Código copiado; compártelo solo con tu dispositivo.");});
                    label(p,auto?"Aceptación automática de cambios seguros · borrados y conflictos requieren revisión.":"Cada propuesta recibida se revisará antes de guardarla.",14,muted,false);gap(p,8);action(p,"Detener anfitrión",true,this::lanPanel);host.start();
                });
        }catch(Exception e){error(e);}
    }
    private void lanPull(String name,boolean auto){
        if(busy||locked||!resumed)return;
        try{LanSync.Peer peer=lanProfiles().client(name);
            task("Conectando con "+name+"…",()->{
                SyncSource source=new SyncSource();source.peer=peer;
                try{source.received=LanSync.pull(peer,getCacheDir(),catalog.photos::raw);source.manifest=source.received.manifest;source.plan=SyncEngine.plan(catalog.data,source.manifest.catalog);return source;}catch(Exception e){source.close();if(auto)return null;throw e;}
            },source->{if(source==null){notice("Anfitrión no disponible; se volverá a intentar.");scheduleLan();return;}lanPending=source;handleLanSource(source,auto);});
        }catch(Exception e){error(e);}
    }
    private void handleLanSource(SyncSource source,boolean auto){
        lanHandler.removeCallbacks(lanTick);
        try{if(LanSync.current(catalog.data,source.manifest.catalog)){
            source.close();lanPending=null;LanSync.Profiles p=lanProfiles();p.mark();saveLan(p);notice("Catálogos al día");
            if(source.hostLabel!=null&&source.hostAuto)startLanHost(source.hostLabel,source.hostAddress,true);else lanPanel();return;
        }}catch(Exception e){error(e);}
        if(auto&&source.plan.conflicts.isEmpty()&&source.plan.deletions==0){
            // Keep a retryable review screen even if local disk validation fails.
            reviewSync(source,new LinkedHashMap<>());task("Aplicando cambios seguros…",()->applySyncSource(source,new LinkedHashMap<>()),result->completeSync(source,result));
        }else{lanAuto=null;reviewSync(source,new LinkedHashMap<>());}
    }
    private void syncFile(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,SYNC_IMPORT);
    }
    private static final class SyncSource{
        PortableArchive.Manifest manifest;SyncEngine.Plan plan;Uri uri;
        LanSync.Received received;LanSync.Peer peer;String hostLabel,hostAddress;boolean hostAuto;
        boolean network(){return received!=null;}
        void close(){if(received!=null)received.close();}
    }
    private InputStream syncInput(SyncSource source)throws Exception{return source.network()?new FileInputStream(source.received.file):getContentResolver().openInputStream(source.uri);}
    private void cancelSync(SyncSource source){if(source.network()){source.close();lanPending=null;lanAuto=null;lanPanel();}else manage();}
    private String applySyncSource(SyncSource source,Map<String,SyncEngine.Choice> choices)throws Exception{
        SyncEngine.Plan plan=source.plan;JSONObject merged=plan.resolve(choices,catalog.device);Set<String> needed=PortableArchive.references(merged),created=new HashSet<>();boolean success=false;
        try{try(InputStream in=syncInput(source)){PortableArchive.read(in,source.manifest,(id,bytes)->{if(needed.contains(id))catalog.photos.store(bytes,created);});}
            catalog.applySync(merged,plan.base);success=true;
        }finally{if(!success)catalog.discardCreated(created);}
        if(source.peer!=null){try{LanSync.push(source.peer,catalog.data,catalog.photos::raw);}catch(Exception e){return "Cambios guardados localmente. El otro dispositivo no recibió la respuesta; vuelve a sincronizar.";}return "Guardado localmente · propuesta recibida por el anfitrión. Revisa su pantalla.";}
        return "Sincronización completa · "+merged.getJSONArray("items").length()+" fichas";
    }
    private void completeSync(SyncSource source,String result){
        if(!source.network()){manage();notice(result);return;}
        source.close();lanPending=null;try{LanSync.Profiles p=lanProfiles();p.mark();saveLan(p);}catch(Exception ignored){}
        notice(result);
        if(source.hostLabel!=null&&source.hostAuto&&resumed&&!locked)startLanHost(source.hostLabel,source.hostAddress,true);
        else lanPanel();
    }
    private void reviewSync(SyncSource source,Map<String,SyncEngine.Choice> choices){
        screen="sync";base();heading("Sincronizar",source.network()?"Red local · "+source.received.photosTransferred+" fotos nuevas recibidas":"Intercambio local · revisión antes de aplicar",()->cancelSync(source));LinearLayout p=scrolling();
        SyncEngine.Plan plan=source.plan;label(p,plan.additions+" nuevas · "+plan.updates+" actualizadas · "+plan.deletions+" eliminadas",17,green,true);
        label(p,plan.unchanged+" sin cambios · "+plan.conflicts.size()+" conflictos",14,muted,false);gap(p,10);
        label(p,"Las fichas ausentes de un archivo no se eliminan. Los borrados explícitos sincronizados se muestran en el resumen. Las definiciones de campos locales prevalecen si difieren.",14,muted,false);gap(p,12);
        for(SyncEngine.Conflict conflict:plan.conflicts){
            label(p,conflict.title(),18,text,true);String status=choices.containsKey(conflict.id)?choices.get(conflict.id).name():"Pendiente";
            String l=conflict.local==null?"Eliminada":conflict.local.optJSONObject("fields").toString(),r=conflict.remote==null?"Eliminada":conflict.remote.optJSONObject("fields").toString();
            label(p,"Local: "+(conflict.local==null?"Eliminada":Catalog.title(conflict.local))+" · Externo: "+(conflict.remote==null?"Eliminada":Catalog.title(conflict.remote)),13,muted,false);
            action(p,"Revisar conflicto · "+status,false,()->{String[] labels=conflict.canBoth()?new String[]{"Conservar local","Usar externa","Conservar ambas como fichas distintas"}:new String[]{"Conservar local","Usar externa"};secureDialog().setTitle(conflict.title()).setMessage("LOCAL:\n"+l+"\n\nEXTERNA:\n"+r).setNegativeButton("Cancelar",null).setNeutralButton(labels[0],(a,b)->{choices.put(conflict.id,SyncEngine.Choice.LOCAL);reviewSync(source,choices);}).setPositiveButton(labels[1],(a,b)->{choices.put(conflict.id,SyncEngine.Choice.REMOTE);reviewSync(source,choices);}).show();});
            if(conflict.canBoth())action(p,"Conservar ambas",false,()->{choices.put(conflict.id,SyncEngine.Choice.BOTH);reviewSync(source,choices);});
        }
        gap(root,8);action(root,"Aplicar sincronización",true,()->{
            if(choices.size()!=plan.conflicts.size()){notice("Resuelve todos los conflictos");return;}
            secureDialog().setTitle("Confirmar sincronización").setMessage("Se aplicarán los cambios y borrados revisados. Se recomienda conservar un respaldo previo.").setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(a,b)->task("Verificando y sincronizando…",()->applySyncSource(source,choices),result->completeSync(source,result))).show();
        });
    }
    private void importFile(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);}
    private void exportFile(int req){
        boolean archive=req==EXPORT_ZIP||req==EXPORT_KATALOG;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.setType(req==REPORT_HTML?"text/html":req==EXPORT_KATALOG?"application/octet-stream":archive?"application/zip":req==EXPORT_JSON?"application/json":"text/csv");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        String date=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());
        String extension=req==REPORT_HTML?".html":req==EXPORT_KATALOG?".katalog":req==EXPORT_ZIP?".zip":req==EXPORT_JSON?".json":".csv";
        String kind=req==GOODREADS_EXPORT?"goodreads-":req==REPORT_HTML?"reporte-":req==REPORT_METRICS?"indicadores-":req==REPORT_INVENTORY?"inventario-":"";
        i.putExtra(Intent.EXTRA_TITLE,"katalog-"+kind+date+extension);
        startActivityForResult(i,req);
    }
    private static final class ImportSource {
        JSONObject portable; CsvImport.Source csv; ArchiveBackup.Manifest archive; Uri uri;
    }
    private ImportSource readImport(Uri uri)throws Exception{
        ImportSource source=new ImportSource();source.uri=uri;
        try(BufferedInputStream stream=new BufferedInputStream(getContentResolver().openInputStream(uri))){
            stream.mark(8);byte[] magic=new byte[4];int n=0,r;while(n<4&&(r=stream.read(magic,n,4-n))>0)n+=r;stream.reset();
            if(ArchiveBackup.hasMagic(magic,n)){source.archive=ArchiveBackup.inspect(stream);source.portable=source.archive.catalog;}
            else{
                String raw=Catalog.read(stream),clean=raw.replaceFirst("^\uFEFF","").trim();
                if(clean.startsWith("{"))source.portable=Catalog.checked(new JSONObject(clean));
                else source.csv=new CsvImport.Source(raw);
            }
        }return source;
    }
    private Spinner spinner(List<String> values,String selected){
        Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,values);
        spinner.setAdapter(adapter);spinner.setSelection(Math.max(0,values.indexOf(selected)));spinner.setBackground(shape(surface,10));return spinner;
    }
    private void mappingScreen(ImportSource source,List<String> selected,String defaultCategory){
        screen="mapping";base();heading("Asociar columnas",source.csv.headers.size()+" columnas · "+Math.max(0,source.csv.rows.size()-1)+" filas",this::manage);
        LinearLayout body=scrolling();label(body,"Categoría cuando no hay columna de categoría",14,muted,true);
        List<String> categories=catalog.categories();if(categories.isEmpty())categories.add("Libros");
        Spinner fallback=spinner(categories,defaultCategory);body.addView(fallback,new LinearLayout.LayoutParams(-1,d(48)));gap(body,16);
        label(body,"Campo de destino para cada columna",17,text,true);gap(body,6);
        label(body,"Los campos se sugieren automáticamente. Puedes cambiar el destino o elegir Omitir.",13,muted,false);gap(body,12);
        LinkedHashSet<String> targetValues=new LinkedHashSet<>(Arrays.asList(Catalog.COMMON));targetValues.addAll(Arrays.asList(CsvImport.SPECIAL));
        for(String cat:catalog.categories()){JSONArray fields=catalog.cats().optJSONArray(cat);for(int i=0;i<fields.length();i++)targetValues.add(fields.optString(i));}
        List<Spinner> selectors=new ArrayList<>();List<List<String>> targets=new ArrayList<>();
        for(int i=0;i<source.csv.headers.size();i++){
            String header=source.csv.headers.get(i);LinearLayout panel=col();panel.setPadding(d(12),d(8),d(12),d(8));panel.setBackground(shape(surface,10));body.addView(panel);
            label(panel,header,15,text,true);label(panel,source.csv.example(i),12,muted,false);gap(panel,4);
            LinkedHashSet<String> values=new LinkedHashSet<>();values.add(CsvImport.IGNORE);values.addAll(targetValues);values.add(header);values.add(selected.get(i));
            List<String> keys=new ArrayList<>(values);List<String> display=new ArrayList<>();
            for(String key:keys)display.add(key.isEmpty()?"Omitir columna":key.equals("category")?"Categoría (por fila)":key.equals("id")?"UUID (id)":key);
            Spinner target=spinner(display,display.get(Math.max(0,keys.indexOf(selected.get(i)))));selectors.add(target);targets.add(keys);panel.addView(target,new LinearLayout.LayoutParams(-1,d(48)));gap(body,8);
        }
        gap(root,8);action(root,"Validar y revisar",true,()->{
            List<String> mapping=new ArrayList<>();for(int i=0;i<selectors.size();i++)mapping.add(targets.get(i).get(selectors.get(i).getSelectedItemPosition()));
            String def=fallback.getSelectedItem().toString();
            task("Validando CSV…",()->CsvImport.parse(source.csv,mapping,def),parsed->{
                if(parsed.catalog.optJSONArray("items").length()==0&&parsed.invalid>0){secureDialog().setTitle("No hay filas válidas").setMessage(String.join("\n",parsed.errors)).setPositiveButton("Revisar",null).show();return;}
                source.portable=parsed.catalog;
                Runnable back=()->mappingScreen(source,mapping,def);
                previewImport(source,parsed,ImportPlanner.Mode.SKIP_POSSIBLE,back);
            });
        });
    }
    private void previewImport(ImportSource source,CsvImport.Parsed csv,ImportPlanner.Mode mode,Runnable back){
        task("Preparando vista previa…",()->ImportPlanner.build(source.portable,catalog.list(),mode),plan->showPlan(source,csv,plan,back,0));
    }
    private void showPlan(ImportSource source,CsvImport.Parsed csv,ImportPlanner.Plan plan,Runnable back,int page){
        screen="importPreview";base();heading("Revisar importación",plan.entries.size()+" registros válidos",back);LinearLayout body=scrolling();
        if(source.archive!=null){label(body,source.archive.refs.size()+" fotografías en el respaldo",14,muted,false);gap(body,8);}
        label(body,"Estrategia",14,muted,true);action(body,plan.mode.label,false,()->{
            List<String> modes=new ArrayList<>();for(ImportPlanner.Mode m:ImportPlanner.Mode.values())modes.add(m.label);
            choose("Coincidencias de importación",modes,s->{for(ImportPlanner.Mode m:ImportPlanner.Mode.values())if(m.label.equals(s)){previewImport(source,csv,m,back);break;}});
        });
        String description=plan.mode==ImportPlanner.Mode.SKIP_POSSIBLE?"No añade UUID existentes ni coincidencias por código o datos bibliográficos."
                :plan.mode==ImportPlanner.Mode.PRESERVE_COPIES?"Mantiene UUID distintos aunque coincidan por ISBN o título. Omite UUID ya existentes."
                :"Reemplaza la ficha completa solo si coincide su UUID. Los UUID distintos se conservan.";
        label(body,description,13,muted,false);gap(body,12);
        LinearLayout metrics=row();for(String value:new String[]{plan.added+" nuevas",plan.updated+" actualizadas",plan.skipped+" omitidas"}){
            TextView t=new TextView(this);t.setText(value);t.setTextSize(15);t.setGravity(Gravity.CENTER);t.setTextColor(green);t.setPadding(d(5),d(12),d(5),d(12));t.setBackground(shape(surface,8));LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);params.setMargins(d(2),0,d(2),0);metrics.addView(t,params);
        }body.addView(metrics);gap(body,8);label(body,plan.possible+" posibles coincidencias por código o ficha",13,muted,false);
        if(csv!=null&&csv.invalid>0){
            gap(body,12);label(body,csv.invalid+" filas inválidas se excluirán si confirmas",16,accent,true);
            for(String e:csv.errors)label(body,e,13,muted,false);
        }
        gap(body,16);label(body,"Vista previa de registros",19,text,true);gap(body,6);
        int start=Math.min(page*25,plan.entries.size()),end=Math.min(start+25,plan.entries.size());
        for(int i=start;i<end;i++){
            ImportPlanner.Entry entry=plan.entries.get(i);LinearLayout card=col();card.setPadding(d(12),d(8),d(12),d(8));card.setBackground(shape(surface,10));body.addView(card);gap(body,6);
            String state=entry.action==ImportPlanner.Action.ADD?"Añadir":entry.action==ImportPlanner.Action.UPDATE?"Actualizar":"Omitir";
            label(card,state+" · "+entry.item.optString("category"),12,entry.action==ImportPlanner.Action.SKIP?accent:green,true);
            label(card,Catalog.title(entry.item),16,text,true);
            String author=Catalog.field(entry.item,"Autor / artista");if(!author.isEmpty())label(card,author,13,muted,false);
            label(card,entry.reason,12,muted,false);
        }
        if(plan.entries.isEmpty())label(body,"Sin fichas: solo se combinarán categorías y campos.",14,muted,false);
        if(plan.entries.size()>25){
            label(body,(start+1)+"–"+end+" de "+plan.entries.size(),13,muted,false);
            if(page>0)action(body,"Página anterior",false,()->showPlan(source,csv,plan,back,page-1));
            if(end<plan.entries.size())action(body,"Página siguiente",false,()->showPlan(source,csv,plan,back,page+1));
        }
        gap(root,8);action(root,"Confirmar importación",true,()->{
            String message="Se añadirán "+plan.added+" fichas y se omitirán "+plan.skipped+".";
            if(plan.updated>0)message+=" Se reemplazarán "+plan.updated+" fichas completas cuyo UUID coincide.";
            if(csv!=null&&csv.invalid>0)message+=" Se excluirán "+csv.invalid+" filas inválidas.";
            secureDialog().setTitle("¿Aplicar los cambios?").setMessage(message).setNegativeButton("Revisar",null).setPositiveButton("Importar",(a,b)->task("Importando colección…",()->{
                if(source.archive!=null){try(InputStream in=getContentResolver().openInputStream(source.uri)){ArchiveBackup.restore(catalog,source.archive,plan,in);}}
                else catalog.applyPlan(plan,false);return plan;
            },done->{manage();notice(done.added+" añadidas · "+done.updated+" actualizadas · "+done.skipped+" omitidas");})).show();
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        afterUnlock(()->handleResult(request,result,intent));
    }
    private void handleResult(int request,int result,Intent intent){
        IntentResult scanned=IntentIntegrator.parseActivityResult(request,result,intent);
        if(scanned!=null){if(lanScanning){lanScanning=false;if(scanned.getContents()!=null)saveLanLink(scanned.getContents(),null);else lanPanel();return;}if(draft!=null&&scanned.getContents()!=null)scanned(scanned.getContents());return;}
        if(request==CAMERA){File file=captureFile;captureFile=null;
            if(result==RESULT_OK&&draft!=null&&file!=null&&file.length()>0){addPhotoUri(FileProvider.getUriForFile(this,getPackageName()+".camera",file),file);}
            else{if(file!=null)file.delete();if(result==RESULT_OK)notice("No se recibió la fotografía");}return;
        }
        if(result!=RESULT_OK||intent==null)return;
        Uri uri=intent.getData();if(uri==null)return;
        if(request==PICK&&draft!=null){addPhotoUri(uri,null);return;}
        if(request==DIGITAL_FILE&&draft!=null){try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);collect();draft.getJSONObject("fields").put(CollectionTypes.FILE,uri.toString());editor();}catch(Exception e){error(e);}return;}
        if(request==GOODREADS_IMPORT){task("Comparando biblioteca…",()->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("No se pudo abrir el CSV");return Goodreads.compare(catalog.list(),Goodreads.parse(Catalog.read(in)));}},this::reviewGoodreads);return;}
        if(request==GOODREADS_EXPORT){Goodreads.Export export=pendingGoodreadsExport;pendingGoodreadsExport=null;if(export==null){notice("Vuelve a preparar la exportación");return;}task("Guardando CSV Goodreads…",()->{try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("No se pudo abrir el destino");out.write(export.csv.getBytes(StandardCharsets.UTF_8));}return true;},ok->notice(export.count+" registros exportados. Importa el CSV en Goodreads."));return;}
        if(request==SYNC_IMPORT){
            task("Preparando sincronización…",()->{SyncSource source=new SyncSource();source.uri=uri;try(InputStream in=getContentResolver().openInputStream(uri)){source.manifest=PortableArchive.inspect(in);}
                if(!source.manifest.catalog.has("sync"))throw new IOException("Este respaldo no tiene revisiones. Usa Importar colección para archivos anteriores a 0.8.0.");
                source.plan=SyncEngine.plan(catalog.data,source.manifest.catalog);return source;
            },source->reviewSync(source,new LinkedHashMap<>()));
        }else if(request==IMPORT){
            task("Leyendo archivo…",()->readImport(uri),source->{
                if(source.csv!=null)mappingScreen(source,source.csv.defaults(),"Libros");
                else previewImport(source,null,ImportPlanner.Mode.PRESERVE_COPIES,this::manage);
            });
        }else if(request==REPORT_HTML||request==REPORT_METRICS||request==REPORT_INVENTORY){
            List<JSONObject> items=reportFiltered?filtered():catalog.list();
            String scope=reportFiltered?"Filtro actual · "+advanced.description(query):"Catálogo completo";
            task("Exportando reporte…",()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("No se pudo abrir destino");
                    Writer writer=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8));
                    if(request==REPORT_INVENTORY)CatalogReport.inventory(items,writer);
                    else{CatalogAnalytics a=new CatalogAnalytics(items);if(request==REPORT_HTML)CatalogReport.html(items,a,scope,writer);else CatalogReport.metrics(a,scope,writer);}
                }return true;
            },ok->notice("Reporte exportado · "+items.size()+" fichas"));
        }else if(request==EXPORT_JSON||request==EXPORT_CSV||request==EXPORT_CSV_DATA||request==EXPORT_ZIP||request==EXPORT_KATALOG){
            task("Exportando respaldo…",()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("No se pudo abrir destino");
                    if(request==EXPORT_ZIP||request==EXPORT_KATALOG)ArchiveBackup.write(catalog,out);
                    else{
                        Writer writer=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8));
                        if(request==EXPORT_JSON)catalog.writeJson(writer);else catalog.writeCsv(writer,request!=EXPORT_CSV_DATA);
                    }
                }return true;
            },ok->notice("Respaldo exportado"));
        }
    }
    private void triple(LinearLayout p,String a,Runnable x,String b,Runnable y,String c,Runnable z){
        LinearLayout r=row();String[] names={a,b,c};Runnable[] actions={x,y,z};for(int i=0;i<3;i++){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i>0)lp.setMargins(d(6),0,0,0);r.addView(button(names[i],false,actions[i]),lp);}p.addView(r);gap(p,6);
    }
    private void options(){
        choose("Vista y acciones",Arrays.asList("Ordenar: "+sort,grid?"Cambiar a lista":"Cambiar a carátulas","Editar varias fichas","Exportar inventario filtrado","Cambiar tema"),v->{
            if(v.startsWith("Ordenar"))choose("Ordenar",Arrays.asList("Recientes","Título A–Z","Título Z–A","Año","Autor A–Z","Adquisición reciente","Categoría"),s->{sort=s;home();});
            else if(v.startsWith("Cambiar a")){grid=!grid;getPreferences(0).edit().putBoolean("grid",grid).apply();home();}
            else if(v.startsWith("Editar"))batch();
            else if(v.startsWith("Exportar")){reportFiltered=true;exportFile(REPORT_INVENTORY);}
            else{dark=!dark;getPreferences(0).edit().putBoolean("dark",dark).apply();colors();home();}
        });
    }
    private void selectMany(String title,List<String> values,Set<String> selected,Runnable done){
        boolean[] checked=new boolean[values.size()];for(int i=0;i<values.size();i++)checked[i]=selected.contains(values.get(i));
        secureDialog().setTitle(title).setMultiChoiceItems(values.toArray(new String[0]),checked,(dlg,i,on)->checked[i]=on)
            .setNegativeButton("Cancelar",null).setNeutralButton("Todas / todos",(dlg,x)->{selected.clear();done.run();})
            .setPositiveButton("Aceptar",(dlg,x)->{selected.clear();for(int i=0;i<values.size();i++)if(checked[i])selected.add(values.get(i));done.run();}).show();
    }
    private EditText filterInput(LinearLayout p,String name,String v,String hint){
        label(p,name,13,muted,true);EditText e=input(v,hint,false);p.addView(e);gap(p,8);return e;
    }
    private Spinner filterSpinner(LinearLayout p,String name,List<String> values,String selected){
        label(p,name,13,muted,true);Spinner s=spinner(values,selected);p.addView(s,new LinearLayout.LayoutParams(-1,d(48)));gap(p,8);return s;
    }
    private String value(EditText e){return e.getText().toString().trim();}
    private String selectLabel(String title,Set<String> s){return title+": "+(s.isEmpty()?"Todas / todos":s.size()==1?s.iterator().next():s.size()+" seleccionados");}
    private void filters(){
        screen="filters";final CatalogFilter f;
        try{f=CatalogFilter.fromJson(advanced.toJson());}catch(Exception e){error(e);home();return;}
        base();heading("Filtros","Combina criterios; dentro de cada grupo basta una coincidencia.",this::home);LinearLayout p=scrolling();
        TextView cats=button(selectLabel("Categorías",f.categories),false,()->{});cats.setOnClickListener(v->selectMany("Categorías",catalog.categories(),f.categories,()->cats.setText(selectLabel("Categorías",f.categories))));p.addView(cats);gap(p,8);
        List<String> stateOptions=new ArrayList<>(Arrays.asList(Catalog.STATES));for(JSONObject o:catalog.list()){String s=Catalog.field(o,"Estado");if(!s.isEmpty()&&!stateOptions.contains(s))stateOptions.add(s);}
        TextView states=button(selectLabel("Estados",f.states),false,()->{});states.setOnClickListener(v->selectMany("Estados",stateOptions,f.states,()->states.setText(selectLabel("Estados",f.states))));p.addView(states);gap(p,14);
        EditText author=filterInput(p,"Autor / artista",f.author,"Contiene"),genre=filterInput(p,"Género",f.genre,"Contiene"),tag=filterInput(p,"Etiqueta",f.tag,"Contiene"),location=filterInput(p,"Ubicación",f.location,"Contiene");
        label(p,"Datos de edición",19,text,true);gap(p,7);
        EditText minYear=filterInput(p,"Año desde",f.yearFrom,"Ej. 1990"),maxYear=filterInput(p,"Año hasta",f.yearTo,"Ej. 2026");
        LinkedHashSet<String> fields=new LinkedHashSet<>(Arrays.asList(Catalog.COMMON));for(String cat:catalog.categories()){JSONArray a=catalog.cats().optJSONArray(cat);for(int i=0;i<a.length();i++)fields.add(a.optString(i));}for(JSONObject o:catalog.list())o.optJSONObject("fields").keys().forEachRemaining(fields::add);
        fields.removeIf(CollectorTools::hidden);List<String> custom=new ArrayList<>();custom.add("Sin campo");custom.addAll(fields);if(!f.field.isEmpty()&&!custom.contains(f.field))custom.add(f.field);
        Spinner field=filterSpinner(p,"Otro campo (incluidos personalizados)",custom,f.field.isEmpty()?"Sin campo":f.field);
        EditText fieldValue=filterInput(p,"Valor del campo",f.value,"Contiene");
        label(p,"Adquisición",19,text,true);gap(p,7);
        EditText minDate=filterInput(p,"Fecha desde",f.dateFrom,"AAAA-MM-DD"),maxDate=filterInput(p,"Fecha hasta",f.dateTo,"AAAA-MM-DD");
        EditText currency=filterInput(p,"Moneda de adquisición",f.currency,"Ej. MXN"),minPrice=filterInput(p,"Precio mínimo",f.priceFrom,"Ej. 100.00"),maxPrice=filterInput(p,"Precio máximo",f.priceTo,"Ej. 900.00");
        Spinner photo=filterSpinner(p,"Carátula",Arrays.asList(CatalogFilter.ALL,CatalogFilter.WITH,CatalogFilter.WITHOUT),f.photo);
        Spinner reading=filterSpinner(p,"Lectura (libros, cómics, mangas, revistas)",Arrays.asList(CatalogFilter.ALL,"Pendiente","En progreso","Terminado","Abandonado"),f.reading);
        gap(root,8);pair(root,"Limpiar filtros",()->{advanced=new CatalogFilter();query="";home();},"Aplicar filtros",()->{
            f.author=value(author);f.genre=value(genre);f.tag=value(tag);f.location=value(location);f.yearFrom=value(minYear);f.yearTo=value(maxYear);f.field=field.getSelectedItemPosition()==0?"":field.getSelectedItem().toString();f.value=value(fieldValue);f.dateFrom=value(minDate);f.dateTo=value(maxDate);f.currency=value(currency).toUpperCase(Locale.ROOT);f.priceFrom=value(minPrice);f.priceTo=value(maxPrice);f.photo=photo.getSelectedItem().toString();f.reading=reading.getSelectedItem().toString();
            try{f.validate();advanced=f;home();}catch(Exception e){error(e);}
        });
    }
    private void summaryCard(LinearLayout r,String number,String name){
        LinearLayout box=col();box.setPadding(d(12),d(12),d(12),d(12));box.setBackground(shape(surface,12));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(d(3),d(3),d(3),d(3));r.addView(box,lp);label(box,number,27,green,true);label(box,name,13,muted,false);
    }
    private void countBars(LinearLayout p,String title,Map<?,Integer> vals,int denominator,boolean percentage,int color){
        label(p,title,20,text,true);gap(p,8);
        if(vals.isEmpty()){label(p,"Sin datos registrados",14,muted,false);gap(p,12);return;}
        for(Map.Entry<?,Integer> e:vals.entrySet()){
            LinearLayout r=row();TextView name=label(r,String.valueOf(e.getKey()),14,text,false);name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            label(r,String.valueOf(e.getValue())+(percentage&&denominator>0?"  ·  "+String.format(Locale.ROOT,"%.0f%%",100.0*e.getValue()/denominator):""),14,muted,true);p.addView(r);
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(Math.max(1,denominator));bar.setProgress(e.getValue());bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(line));p.addView(bar,new LinearLayout.LayoutParams(-1,d(12)));gap(p,8);
        }gap(p,8);
    }
    private void stats(){
        screen="stats";base();List<JSONObject> items=statsFiltered?filtered():catalog.list();CatalogAnalytics a=new CatalogAnalytics(items);
        heading("Estadísticas",statsFiltered?"Filtro actual · "+a.total+" fichas":"Catálogo completo · "+a.total+" fichas",this::home);LinearLayout p=scrolling();
        pair(p,statsFiltered?"Ver catálogo completo":"Usar filtros actuales",()->{statsFiltered=!statsFiltered;stats();},"Exportar reporte",()->{
            choose("Formato del reporte",Arrays.asList("HTML imprimible","CSV de indicadores","CSV de inventario"),s->{reportFiltered=statsFiltered;exportFile(s.startsWith("HTML")?REPORT_HTML:s.contains("indicadores")?REPORT_METRICS:REPORT_INVENTORY);});
        });
        if(statsFiltered){label(p,advanced.description(query),13,muted,false);gap(p,8);}
        LinearLayout r=row();summaryCard(r,String.valueOf(a.total),"Registros");summaryCard(r,String.valueOf(a.owned),"Fichas propias");p.addView(r);
        r=row();summaryCard(r,String.valueOf(a.copies),"Ejemplares propios");summaryCard(r,String.valueOf(a.wanted),"Deseados / reservados");p.addView(r);
        r=row();summaryCard(r,String.valueOf(a.loaned),"Préstamos activos");summaryCard(r,String.valueOf(a.missingCover),"Sin carátula");p.addView(r);gap(p,12);
        if(a.invalidCopies>0)label(p,a.invalidCopies+" fichas con cantidad inválida excluidas del conteo de ejemplares.",13,accent,false);
        List<Map.Entry<String,Integer>> ranked=new ArrayList<>(a.categories.entrySet());ranked.sort(Map.Entry.<String,Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));Map<String,Integer> sorted=new LinkedHashMap<>();for(Map.Entry<String,Integer> e:ranked)sorted.put(e.getKey(),e.getValue());
        countBars(p,"Composición por categoría",sorted,a.total,true,green);countBars(p,"Estados de la colección",a.states,a.total,true,accent);
        int readers=0;for(int n:a.reading.values())readers+=n;countBars(p,"Lectura de fichas propias",a.reading,readers,true,c(dark?"#83a598":"#458588"));
        label(p,"Adquisiciones y valor actual",20,text,true);gap(p,6);label(p,"Importes totales declarados por ficha propia; cada moneda se analiza por separado.",13,muted,false);gap(p,8);
        Set<String> currencies=new TreeSet<>(a.costs.keySet());currencies.addAll(a.values.keySet());
        if(currencies.isEmpty())label(p,"Añade precios o valor estimado para consultar importes.",14,muted,false);
        for(String currency:currencies){
            LinearLayout box=col();box.setBackground(shape(surface,12));box.setPadding(d(12),d(12),d(12),d(12));p.addView(box);label(box,currency,16,accent,true);
            CatalogAnalytics.Amount cost=a.costs.get(currency),val=a.values.get(currency);
            label(box,"Costo: "+(cost==null?"Sin dato":CatalogAnalytics.amount(cost.sum)+" · "+cost.count+"/"+a.owned+" fichas"),16,text,true);
            label(box,"Valor estimado: "+(val==null?"Sin dato":CatalogAnalytics.amount(val.sum)+" · "+val.count+"/"+a.owned+" fichas"),16,green,true);gap(p,8);
        }
        label(p,"Adquisiciones por mes",20,text,true);label(p,a.datedAcquisitions+" con fecha válida · "+a.undatedAcquisitions+" sin fecha válida (fichas propias)",13,muted,false);gap(p,8);
        List<java.time.YearMonth> months=new ArrayList<>(a.acquisitions.keySet());Map<java.time.YearMonth,Integer> recent=new LinkedHashMap<>();int maximum=1;
        for(int i=Math.max(0,months.size()-12);i<months.size();i++){java.time.YearMonth m=months.get(i);int n=a.acquisitions.get(m);recent.put(m,n);maximum=Math.max(maximum,n);}
        countBars(p,"Últimos meses con adquisiciones registradas",recent,maximum,false,c(dark?"#8ec07c":"#427b58"));
        label(p,"Evolución de valoraciones",20,text,true);gap(p,6);
        label(p,"Último valor conocido al cierre del mes, solo de las fichas propias actuales con historial. Hasta 24 meses. No representa el valor total real de la colección en fechas pasadas.",13,muted,false);gap(p,8);
        if(a.history.isEmpty())label(p,"Registra valoraciones con fecha desde el detalle de las fichas.",14,muted,false);
        for(Map.Entry<String,List<CatalogAnalytics.Point>> e:a.history.entrySet()){
            label(p,e.getKey(),17,accent,true);List<CatalogAnalytics.Point> points=e.getValue();ValuationChart chart=new ValuationChart(this,points,muted,line,green);chart.setBackground(shape(surface,12));p.addView(chart,new LinearLayout.LayoutParams(-1,d(180)));
            CatalogAnalytics.Point last=points.get(points.size()-1);label(p,"Último cierre: "+last.month+" · "+(last.sum==null?"Sin dato":CatalogAnalytics.amount(last.sum)+" "+e.getKey())+" · "+last.known+"/"+a.owned+" fichas",13,muted,false);gap(p,5);
            action(p,"Ver valores mensuales",false,()->{List<String> lines=new ArrayList<>();for(CatalogAnalytics.Point point:points)lines.add(point.month+"   "+(point.sum==null?"Sin dato":CatalogAnalytics.amount(point.sum)+" "+e.getKey())+"   ("+point.known+"/"+a.owned+" fichas)");secureDialog().setTitle("Valores mensuales · "+e.getKey()).setItems(lines.toArray(new String[0]),null).setPositiveButton("Cerrar",null).show();});
        }
        gap(p,8);label(p,"Series y tomos",20,text,true);gap(p,8);if(a.series.isEmpty())label(p,"Añade serie, número y total en las fichas.",14,muted,false);
        for(CollectorTools.Series s:a.series){label(p,s.name+" · "+s.category+(s.edition.isEmpty()?"":" · "+s.edition),16,text,true);label(p,s.summary(),14,muted,false);gap(p,9);}
    }
    @Override public void onBackPressed(){if(locked){finishAndRemoveTask();return;}if(screen.equals("lanhost")){lanPanel();return;}if(screen.equals("lan")){manage();return;}if(screen.equals("sync")&&lanPending!=null){cancelSync(lanPending);return;}if(screen.equals("security")||screen.equals("updates")||screen.equals("sync")||screen.equals("goodreads")||screen.equals("fieldSettings")){manage();return;}if(screen.equals("editor"))confirmBack();else if((screen.equals("mapping")||screen.equals("importPreview"))&&catalog!=null)manage();else if(!screen.equals("home")&&catalog!=null)home();else super.onBackPressed();}
}
