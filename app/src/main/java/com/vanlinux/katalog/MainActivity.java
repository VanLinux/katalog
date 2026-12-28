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
import org.json.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int IMPORT=30, EXPORT_JSON=31, EXPORT_CSV=32, PICK=33, CAMERA=34;
    private Catalog catalog;
    private boolean dark=true, grid=true;
    private int bg, surface, text, muted, accent, green, line;
    private LinearLayout root, results, photoStrip;
    private ScrollView content;
    private String category="Todas", status="Todos", query="", sort="Recientes", screen="home";
    private JSONObject draft;
    private final Map<String, EditText> inputs=new LinkedHashMap<>();
    private Spinner stateInput;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        dark=getPreferences(0).getBoolean("dark",true);grid=getPreferences(0).getBoolean("grid",true);
        colors();
        try {catalog=new Catalog(this);home();}
        catch(Exception e){base();label(root,"No se pudo abrir Katalog",26,text,true);label(root,"Los datos no se han sobrescrito. "+e.getMessage(),15,muted,false);}
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(catalog!=null&&screen.equals("home"))home();}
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
        new AlertDialog.Builder(this).setTitle(title).setItems(choices.toArray(new String[0]),(dlg,idx)->next.accept(choices.get(idx))).setNegativeButton("Cancelar",null).show();
    }
    private void notice(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private void error(Exception e){new AlertDialog.Builder(this).setTitle("No se pudo completar").setMessage(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()).setPositiveButton("Aceptar",null).show();}
    private void home(){
        screen="home";draft=null;base();heading("katalog","Tu colección personal",null);
        LinearLayout top=row();
        TextView total=label(top,catalog.items().length()+" registros",15,green,true);total.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        top.addView(button(dark?"Modo claro":"Modo oscuro",false,()->{dark=!dark;getPreferences(0).edit().putBoolean("dark",dark).apply();colors();home();}));root.addView(top);gap(root,12);
        EditText search=input(query,"Buscar título, autor, ISBN, etiqueta…",false);root.addView(search);gap(root,8);
        pair(root,"Categoría: "+category,()->{List<String> a=new ArrayList<>(Arrays.asList("Todas"));a.addAll(catalog.categories());choose("Categoría",a,s->{category=s;home();});},
            "Estado: "+status,()->{List<String> a=new ArrayList<>(Arrays.asList("Todos"));a.addAll(Arrays.asList(Catalog.STATES));choose("Estado",a,s->{status=s;home();});});
        pair(root,sort,()->choose("Ordenar",Arrays.asList("Recientes","Título A–Z","Título Z–A","Año"),s->{sort=s;home();}),
            grid?"Vista: carátulas":"Vista: lista",()->{grid=!grid;getPreferences(0).edit().putBoolean("grid",grid).apply();home();});
        results=scrolling();populate();
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){query=s.toString();populate();} public void afterTextChanged(Editable e){}});
        gap(root,8);action(root,"+  Nuevo registro",true,this::newItem);
        pair(root,"Estadísticas",this::stats,"Administrar",this::manage);
    }
    private List<JSONObject> filtered(){
        List<JSONObject> all=catalog.list();String q=query.trim().toLowerCase(Locale.ROOT);
        all.removeIf(o->(!category.equals("Todas")&&!category.equals(o.optString("category")))||(!status.equals("Todos")&&!status.equals(Catalog.field(o,"Estado")))||(!q.isEmpty()&&!(o.optString("category")+" "+o.optJSONObject("fields")).toLowerCase(Locale.ROOT).contains(q)));
        Comparator<JSONObject> byTitle=Comparator.comparing(o->Catalog.title(o).toLowerCase(Locale.ROOT));
        if(sort.equals("Título A–Z"))all.sort(byTitle);else if(sort.equals("Título Z–A"))all.sort(byTitle.reversed());else if(sort.equals("Año"))all.sort(Comparator.comparing(o->Catalog.field(o,"Año")));else all.sort(Comparator.comparingLong((JSONObject o)->o.optLong("updatedAt")).reversed());
        return all;
    }
    private void populate(){
        results.removeAllViews();List<JSONObject> all=filtered();
        if(all.isEmpty()){gap(results,24);label(results,catalog.items().length()==0?"Tu colección empieza aquí":"No hay coincidencias",21,text,true);gap(results,8);label(results,catalog.items().length()==0?"Añade tu primer libro, disco, cómic u otro objeto.":"Cambia los filtros o la búsqueda.",15,muted,false);return;}
        int width=(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);
        int cols=grid?Math.max(2,Math.min(5,(width-24)/165)):1;
        LinearLayout r=null;
        for(int i=0;i<all.size();i++){if(i%cols==0){r=row();r.setGravity(Gravity.TOP);results.addView(r);gap(results,10);}
            JSONObject item=all.get(i);LinearLayout card=grid?col():row();card.setPadding(d(10),d(10),d(10),d(10));card.setBackground(shape(surface,12));card.setOnClickListener(v->open(item));card.setClickable(true);card.setFocusable(true);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.setMargins(d(3),0,d(3),0);r.addView(card,cp);
            ImageView cover=cover(item);card.addView(cover,grid?new LinearLayout.LayoutParams(-1,d(155)):new LinearLayout.LayoutParams(d(58),d(76)));
            LinearLayout info=col();if(grid){gap(card,8);card.addView(info);}else{LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.setMargins(d(12),0,0,0);card.addView(info,ip);}
            label(info,item.optString("category"),11,accent,true);
            TextView title=label(info,Catalog.title(item),17,text,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            TextView author=label(info,Catalog.field(item,"Autor / artista"),13,muted,false);author.setMaxLines(1);author.setEllipsize(TextUtils.TruncateAt.END);
            label(info,Catalog.field(item,"Estado"),12,green,false);
        }
        if(r!=null && all.size()%cols!=0)for(int i=all.size()%cols;i<cols;i++)r.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
    }
    private ImageView cover(JSONObject item){
        ImageView image=new ImageView(this);image.setBackground(shape(line,8));image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        JSONArray a=item.optJSONArray("photos");if(a!=null&&a.length()>0){Bitmap b=decode(a.optString(0));if(b!=null){image.setImageBitmap(b);return image;}}
        image.setImageResource(android.R.drawable.ic_menu_gallery);image.setColorFilter(muted);image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);image.setContentDescription("Sin fotografía");return image;
    }
    private Bitmap decode(String encoded){try{byte[] b=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,opt);if(opt.outWidth<1||opt.outHeight<1)return null;opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>1300)opt.inSampleSize*=2;opt.inJustDecodeBounds=false;return BitmapFactory.decodeByteArray(b,0,b.length,opt);}catch(Exception e){return null;}}
    private void newItem(){choose("Tipo de objeto",catalog.categories(),s->{try{draft=Catalog.item(s);editor();}catch(Exception e){error(e);}});}
    private void open(JSONObject item){try{draft=Catalog.copy(item);editor();}catch(Exception e){error(e);}}
    private void editor(){
        screen="editor";base();inputs.clear();stateInput=null;
        heading("Ficha",draft.optString("category"),this::confirmBack);LinearLayout body=scrolling();
        photoStrip=col();body.addView(photoStrip);showPhotos();pair(body,"Tomar foto",this::camera,"Elegir imagen",this::pick);
        JSONObject values=draft.optJSONObject("fields");LinkedHashSet<String> fields=new LinkedHashSet<>(Arrays.asList(Catalog.COMMON));
        JSONArray template=catalog.cats().optJSONArray(draft.optString("category"));for(int i=0;template!=null&&i<template.length();i++)fields.add(template.optString(i));
        values.keys().forEachRemaining(fields::add);
        for(String k:fields){if("Estado".equals(k)){label(body,k,13,muted,true);stateInput=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Catalog.STATES);stateInput.setAdapter(a);int pos=Arrays.asList(Catalog.STATES).indexOf(values.optString(k));stateInput.setSelection(Math.max(0,pos));stateInput.setBackground(shape(surface,10));body.addView(stateInput,new LinearLayout.LayoutParams(-1,d(48)));gap(body,10);continue;}
            label(body,k.equals("Título")?"Título *":k,13,muted,true);gap(body,4);EditText edit=input(values.optString(k),k,k.equals("Notas"));body.addView(edit);inputs.put(k,edit);gap(body,10);}
        action(body,"+  Campo de esta ficha",false,()->{collect();askText("Nuevo campo","Nombre",name->{if(draft.optJSONObject("fields").has(name)||Arrays.asList(Catalog.COMMON).contains(name)){notice("Ese campo ya existe");return;}try{draft.optJSONObject("fields").put(name,"");editor();}catch(Exception e){error(e);}});});
        if(catalog.list().stream().anyMatch(o->o.optString("id").equals(draft.optString("id"))))action(body,"Eliminar registro",false,()->new AlertDialog.Builder(this).setTitle("Eliminar registro").setMessage("Se eliminará esta ficha y sus fotografías.").setNegativeButton("Cancelar",null).setPositiveButton("Eliminar",(a,b)->{try{catalog.delete(draft.optString("id"));home();}catch(Exception e){error(e);}}).show());
        gap(root,8);action(root,"Guardar registro",true,this::saveDraft);
    }
    private void collect(){if(draft==null)return;try{JSONObject f=draft.getJSONObject("fields");for(Map.Entry<String,EditText> e:inputs.entrySet())f.put(e.getKey(),e.getValue().getText().toString().trim());if(stateInput!=null)f.put("Estado",stateInput.getSelectedItem().toString());}catch(JSONException e){throw new IllegalStateException(e);}}
    private void saveDraft(){collect();if(Catalog.title(draft).trim().isEmpty()){notice("Escribe un título");return;}
        Set<String> codes=Catalog.codes(draft);for(JSONObject other:catalog.list())if(!other.optString("id").equals(draft.optString("id"))&&!Collections.disjoint(codes,Catalog.codes(other))){new AlertDialog.Builder(this).setTitle("Posible duplicado").setMessage("Coincide un código con "+Catalog.title(other)+". ¿Guardar otro ejemplar?").setNegativeButton("Revisar",null).setPositiveButton("Guardar",(a,b)->persist()).show();return;}persist();}
    private void persist(){try{catalog.save(draft);((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);home();notice("Registro guardado");}catch(Exception e){error(e);}}
    private void confirmBack(){new AlertDialog.Builder(this).setTitle("Salir de la ficha").setMessage("Los cambios sin guardar se perderán.").setNegativeButton("Seguir editando",null).setPositiveButton("Salir",(a,b)->home()).show();}
    private void showPhotos(){
        photoStrip.removeAllViews();JSONArray pics=draft.optJSONArray("photos");label(photoStrip,"Fotografías  ·  "+pics.length()+"/12",14,muted,true);gap(photoStrip,8);
        if(pics.length()==0){TextView t=label(photoStrip,"Sin carátula",20,muted,false);t.setGravity(Gravity.CENTER);t.setBackground(shape(surface,10));t.setHeight(d(125));}
        else{HorizontalScrollView h=new HorizontalScrollView(this);LinearLayout r=row();h.addView(r);photoStrip.addView(h);for(int i=0;i<pics.length();i++){int index=i;LinearLayout a=col();ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setImageBitmap(decode(pics.optString(i)));a.addView(img,new LinearLayout.LayoutParams(d(124),d(156)));a.addView(button(i==0?"Portada · Quitar":"Quitar",false,()->{pics.remove(index);showPhotos();}));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.setMargins(0,0,d(8),0);r.addView(a,p);}}
        gap(photoStrip,10);
    }
    private void camera(){if(draft.optJSONArray("photos").length()>=12){notice("Máximo: 12 fotografías");return;}try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),CAMERA);}catch(ActivityNotFoundException e){notice("No hay cámara disponible");}}
    private void pick(){if(draft.optJSONArray("photos").length()>=12){notice("Máximo: 12 fotografías");return;}Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);}
    private void addPhoto(Bitmap b)throws Exception{if(b==null)throw new IOException("No se pudo leer la imagen");float scale=Math.min(1f,1100f/Math.max(b.getWidth(),b.getHeight()));if(scale<1)b=Bitmap.createScaledBitmap(b,Math.max(1,(int)(b.getWidth()*scale)),Math.max(1,(int)(b.getHeight()*scale)),true);
        ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.JPEG,82,out);draft.optJSONArray("photos").put(android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP));showPhotos();}
    private Bitmap loadPhoto(Uri uri)throws IOException{
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Formato de imagen inválido");
        o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2200)o.inSampleSize*=2;o.inJustDecodeBounds=false;
        try(InputStream in=getContentResolver().openInputStream(uri)){return BitmapFactory.decodeStream(in,null,o);}
    }
    private void askText(String title,String hint,java.util.function.Consumer<String> next){EditText e=input("",hint,false);AlertDialog dlg=new AlertDialog.Builder(this).setTitle(title).setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Aceptar",null).create();dlg.setOnShowListener(v->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{String s=e.getText().toString().trim();if(s.isEmpty()){e.setError("Escribe un nombre");return;}dlg.dismiss();next.accept(s);}));dlg.show();}
    private void manage(){
        screen="manage";base();heading("Administrar","Categorías y respaldo",this::home);LinearLayout p=scrolling();
        action(p,"+  Crear categoría",true,()->askText("Categoría nueva","Nombre",s->{try{if(s.equals("Todas")||catalog.cats().has(s))throw new IOException("La categoría ya existe");catalog.category(s,null);manage();}catch(Exception e){error(e);}}));
        for(String cat:catalog.categories()){JSONArray f=catalog.cats().optJSONArray(cat);label(p,cat,18,text,true);label(p,f.length()+" campos especializados",13,muted,false);action(p,"+ Campo de "+cat,false,()->askText("Campo para "+cat,"Nombre",s->{try{catalog.category(cat,s);manage();}catch(Exception e){error(e);}}));}
        gap(p,12);label(p,"Datos y respaldos",20,text,true);gap(p,8);
        action(p,"Importar CSV / JSON",false,this::importFile);action(p,"Exportar JSON completo",false,()->exportFile(EXPORT_JSON));action(p,"Exportar CSV",false,()->exportFile(EXPORT_CSV));
        label(p,"JSON incluye categorías, campos y fotos. CSV contiene columnas editables y metadatos de respaldo. Importar combina registros sin sobrescribir identificadores existentes.",13,muted,false);
        gap(p,10);action(p,"Ver actualizaciones en GitHub",false,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/VanLinux/katalog/releases")));}catch(Exception e){error(e);}});
        label(p,"Katalog 0.1.0  ·  Desarrollo",13,muted,false);
    }
    private void importFile(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);}
    private void exportFile(int req){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType(req==EXPORT_JSON?"application/json":"text/csv");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,req==EXPORT_JSON?"katalog-backup.json":"katalog.csv");startActivityForResult(i,req);}
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);if(result!=RESULT_OK||intent==null)return;
        try{
            if(request==CAMERA&&draft!=null){Bundle e=intent.getExtras();addPhoto(e==null?null:(Bitmap)e.get("data"));return;}
            Uri uri=intent.getData();if(uri==null)return;
            if(request==PICK&&draft!=null){addPhoto(loadPhoto(uri));return;}
            if(request==IMPORT){
                String raw;try(InputStream in=getContentResolver().openInputStream(uri)){raw=Catalog.read(in);}
                String clean=raw.replaceFirst("^\uFEFF","").trim();JSONObject incoming=clean.startsWith("{")?Catalog.checked(new JSONObject(clean)):Catalog.fromCsv(raw);
                int count=incoming.getJSONArray("items").length();new AlertDialog.Builder(this).setTitle("Importar "+count+" registros").setMessage("Se combinará con tu catálogo actual. Los identificadores ya existentes se omitirán sin reemplazar los datos.").setNegativeButton("Cancelar",null).setPositiveButton("Importar",(a,b)->{try{int n=catalog.merge(incoming);manage();notice(n+" registros añadidos");}catch(Exception e){error(e);}}).show();
            }else if(request==EXPORT_JSON||request==EXPORT_CSV){
                String raw=request==EXPORT_JSON?catalog.data.toString(2):catalog.csv();try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("No se pudo abrir el destino");out.write(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));}notice("Respaldo exportado");
            }
        }catch(Exception e){error(e);}
    }
    private void stats(){
        screen="stats";base();heading("Estadísticas","Resumen de tu catálogo",this::home);LinearLayout p=scrolling();
        Map<String,Integer> counts=new LinkedHashMap<>(),states=new LinkedHashMap<>();Map<String,Double> prices=new TreeMap<>(),values=new TreeMap<>();
        Map<String,TreeSet<Integer>> series=new TreeMap<>();Map<String,Integer> totals=new TreeMap<>();
        for(JSONObject o:catalog.list()){
            counts.merge(o.optString("category"),1,Integer::sum);states.merge(Catalog.field(o,"Estado"),1,Integer::sum);
            if(!Arrays.asList("Deseado","Reservado","Vendido").contains(Catalog.field(o,"Estado"))){
                String currency=Catalog.field(o,"Moneda").trim().toUpperCase(Locale.ROOT);if(currency.isEmpty())currency="Sin moneda";
                addMoney(prices,currency,Catalog.field(o,"Precio"));addMoney(values,currency,Catalog.field(o,"Valor estimado"));
                String s=Catalog.field(o,"Serie");if(!s.isEmpty()){String k=o.optString("category")+" · "+s+" · "+Catalog.field(o,"Edición");TreeSet<Integer> set=series.computeIfAbsent(k,x->new TreeSet<>());
                    try{int n=Integer.parseInt(Catalog.field(o,"Número / tomo"));if(n>0)set.add(n);}catch(Exception ignored){}try{int n=Integer.parseInt(Catalog.field(o,"Total de tomos"));if(n>0)totals.merge(k,n,Math::max);}catch(Exception ignored){}}
            }
        }
        label(p,String.valueOf(catalog.items().length()),42,green,true);label(p,"Registros en el catálogo",15,muted,false);gap(p,20);
        label(p,"Distribución por categoría",20,text,true);gap(p,8);
        for(Map.Entry<String,Integer> e:counts.entrySet()){label(p,e.getKey()+"  ·  "+e.getValue(),15,text,false);ProgressBar b=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);b.setMax(Math.max(1,catalog.items().length()));b.setProgress(e.getValue());p.addView(b,new LinearLayout.LayoutParams(-1,d(12)));gap(p,8);}
        gap(p,12);label(p,"Estados",20,text,true);for(Map.Entry<String,Integer> e:states.entrySet())label(p,e.getKey()+": "+e.getValue(),15,muted,false);
        gap(p,16);label(p,"Importes declarados (colección)",20,text,true);for(String k:prices.keySet())label(p,"Adquisiciones: "+k+" "+String.format(Locale.US,"%,.2f",prices.get(k)),15,text,false);for(String k:values.keySet())label(p,"Valor estimado: "+k+" "+String.format(Locale.US,"%,.2f",values.get(k)),15,text,false);
        gap(p,16);label(p,"Series y tomos",20,text,true);if(series.isEmpty())label(p,"Añade serie, número y total de tomos en la ficha.",14,muted,false);
        for(String k:series.keySet()){TreeSet<Integer> owned=series.get(k);Integer total=totals.get(k);label(p,k,16,text,true);if(total==null)label(p,owned.size()+" tomos registrados",14,muted,false);else{int n=owned.headSet(total,true).size();label(p,n+" de "+total+" tomos",14,green,true);if(total<=500){ArrayList<String> missing=new ArrayList<>();for(int i=1;i<=total;i++)if(!owned.contains(i))missing.add(String.valueOf(i));label(p,missing.isEmpty()?"Completa":"Faltantes: "+String.join(", ",missing),14,muted,false);}}gap(p,12);}
    }
    private void addMoney(Map<String,Double> m,String k,String value){try{double n=Double.parseDouble(value);if(Double.isFinite(n)&&n>=0)m.merge(k,n,Double::sum);}catch(Exception ignored){}}
    @Override public void onBackPressed(){if(screen.equals("editor"))confirmBack();else if(!screen.equals("home")&&catalog!=null)home();else super.onBackPressed();}
}
