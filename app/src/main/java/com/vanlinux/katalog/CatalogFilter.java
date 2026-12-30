package com.vanlinux.katalog;

import org.json.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;

/** Combined, local filters. OR within category/status; AND across criteria. */
final class CatalogFilter {
    static final String ALL="Cualquiera", WITH="Con carátula", WITHOUT="Sin carátula";
    final Set<String> categories=new LinkedHashSet<>(),states=new LinkedHashSet<>();
    String author="",tag="",location="",genre="",field="",value="",yearFrom="",yearTo="",dateFrom="",dateTo="",priceFrom="",priceTo="",currency="",photo=ALL,reading=ALL;
    static String norm(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ");}
    static boolean contains(String actual,String wanted){return norm(actual).contains(norm(wanted));}
    static LocalDate date(String s){try{String v=s.trim();if(!v.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")||v.startsWith("0000"))return null;return LocalDate.parse(v);}catch(Exception e){return null;}}
    static Integer year(String s){try{if(!s.trim().matches("[0-9]{1,4}"))return null;int n=Integer.parseInt(s.trim());return n>0?n:null;}catch(Exception e){return null;}}
    static BigDecimal money(String s){try{BigDecimal n=new BigDecimal(s.trim());return n.signum()>=0&&n.precision()<=24&&Math.abs((long)n.scale())<=12&&n.compareTo(new BigDecimal("1000000000000000000"))<=0?n:null;}catch(Exception e){return null;}}
    static String currency(String s){String n=s.trim().toUpperCase(Locale.ROOT);return n.isEmpty()?"Sin moneda":n;}
    static String valueCurrency(JSONObject o){String s=Catalog.field(o,"Moneda de valoración");return currency(s.trim().isEmpty()?Catalog.field(o,"Moneda"):s);}
    static boolean cover(JSONObject o){JSONArray a=o.optJSONArray("photos");return a!=null&&a.length()>0;}
    static String reading(JSONObject o){
        if(!CollectorTools.readable(o))return "No aplica";
        if("Abandonado".equals(Catalog.field(o,"Estado de lectura")))return "Abandonado";String p=Catalog.field(o,CollectorTools.PROGRESS);try{int n=Integer.parseInt(p);if(n>=0&&n<=100)return n==100?"Terminado":n==0?"Pendiente":"En progreso";}catch(Exception ignored){}
        String s=norm(Catalog.field(o,"Estado de lectura"));if(Arrays.asList("terminado","leido","completado").contains(s))return "Terminado";if(Arrays.asList("en progreso","leyendo","en lectura").contains(s))return "En progreso";return "Pendiente";
    }
    static boolean search(JSONObject o,String query){
        String q=norm(query);if(q.isEmpty())return true;
        String code=Catalog.normalizedCode(query);
        if(code.matches("[0-9X]{8,14}")){
            for(String k:Catalog.codes(o))if(k.contains(code))return true;
            String isbn=Isbn.canonical(code);if(isbn!=null&&Catalog.codes(o).contains(isbn))return true;
        }
        StringBuilder text=new StringBuilder(o.optString("category"));JSONObject f=o.optJSONObject("fields");
        if(f!=null){Iterator<String> keys=f.keys();while(keys.hasNext()){String k=keys.next();if(!CollectorTools.hidden(k))text.append(' ').append(f.optString(k));}}
        String hay=norm(text.toString());for(String token:q.split(" "))if(!hay.contains(token))return false;return true;
    }
    boolean matches(JSONObject o,String query){
        if(!categories.isEmpty()&&!categories.contains(o.optString("category")))return false;
        if(!states.isEmpty()&&!states.contains(Catalog.field(o,"Estado")))return false;
        if(!contains(Catalog.field(o,"Autor / artista"),author)||!contains(Catalog.field(o,"Etiquetas"),tag)||!contains(Catalog.field(o,"Ubicación"),location)||!contains(Catalog.field(o,"Género"),genre))return false;
        if(!field.isEmpty()&&!value.isEmpty()&&!contains(Catalog.field(o,field),value))return false;
        if(WITH.equals(photo)&&!cover(o)||WITHOUT.equals(photo)&&cover(o))return false;
        if(!ALL.equals(reading)&&(!CollectorTools.readable(o)||!reading.equals(reading(o))))return false;
        if(!yearFrom.isEmpty()||!yearTo.isEmpty()){Integer n=year(Catalog.field(o,"Año"));if(n==null||!yearFrom.isEmpty()&&n<year(yearFrom)||!yearTo.isEmpty()&&n>year(yearTo))return false;}
        if(!dateFrom.isEmpty()||!dateTo.isEmpty()){LocalDate n=date(Catalog.field(o,"Fecha de adquisición"));if(n==null||!dateFrom.isEmpty()&&n.isBefore(date(dateFrom))||!dateTo.isEmpty()&&n.isAfter(date(dateTo)))return false;}
        if(!currency.isEmpty()&&!currency(Catalog.field(o,"Moneda")).equals(currency(currency)))return false;
        if(!priceFrom.isEmpty()||!priceTo.isEmpty()){BigDecimal n=money(Catalog.field(o,"Precio"));if(n==null||!priceFrom.isEmpty()&&n.compareTo(money(priceFrom))<0||!priceTo.isEmpty()&&n.compareTo(money(priceTo))>0)return false;}
        return search(o,query);
    }
    void validate()throws IOException{
        if(!yearFrom.isEmpty()&&year(yearFrom)==null||!yearTo.isEmpty()&&year(yearTo)==null)throw new IOException("Año inválido (1–9999)");
        if(!yearFrom.isEmpty()&&!yearTo.isEmpty()&&year(yearFrom)>year(yearTo))throw new IOException("El año inicial supera al final");
        if(!dateFrom.isEmpty()&&date(dateFrom)==null||!dateTo.isEmpty()&&date(dateTo)==null)throw new IOException("Usa fechas AAAA-MM-DD");
        if(!dateFrom.isEmpty()&&!dateTo.isEmpty()&&date(dateFrom).isAfter(date(dateTo)))throw new IOException("La fecha inicial supera a la final");
        if(!priceFrom.isEmpty()&&money(priceFrom)==null||!priceTo.isEmpty()&&money(priceTo)==null)throw new IOException("Importe inválido; usa punto decimal");
        if(!priceFrom.isEmpty()&&!priceTo.isEmpty()&&money(priceFrom).compareTo(money(priceTo))>0)throw new IOException("El importe mínimo supera al máximo");
        if((!priceFrom.isEmpty()||!priceTo.isEmpty())&&currency.isEmpty())throw new IOException("Indica la moneda para comparar precios");
        if(!currency.isEmpty()&&!currency.matches("[A-Z]{3}"))throw new IOException("Moneda de tres letras, por ejemplo MXN");
        if(!value.isEmpty()&&field.isEmpty())throw new IOException("Elige el campo personalizado");
    }
    String description(String query){
        List<String> a=new ArrayList<>();
        if(!query.trim().isEmpty())a.add("Búsqueda: "+query.trim());
        if(!categories.isEmpty())a.add("Categorías: "+String.join(", ",categories));if(!states.isEmpty())a.add("Estados: "+String.join(", ",states));
        add(a,"Autor",author);add(a,"Etiqueta",tag);add(a,"Ubicación",location);add(a,"Género",genre);add(a,field,value);
        if(!yearFrom.isEmpty()||!yearTo.isEmpty())a.add("Año: "+range(yearFrom,yearTo));
        if(!dateFrom.isEmpty()||!dateTo.isEmpty())a.add("Adquisición: "+range(dateFrom,dateTo));
        if(!priceFrom.isEmpty()||!priceTo.isEmpty())a.add("Precio: "+range(priceFrom,priceTo)+" "+currency);
        else add(a,"Moneda",currency);
        if(!ALL.equals(photo))a.add(photo);if(!ALL.equals(reading))a.add("Lectura: "+reading);
        return a.isEmpty()?"Sin filtros":String.join(" · ",a);
    }
    private static void add(List<String> a,String k,String v){if(!v.isEmpty())a.add(k+": "+v);}
    private static String range(String a,String b){return (a.isEmpty()?"…":a)+" – "+(b.isEmpty()?"…":b);}
    int count(){int n=0;for(boolean b:new boolean[]{!categories.isEmpty(),!states.isEmpty(),!author.isEmpty(),!tag.isEmpty(),!location.isEmpty(),!genre.isEmpty(),!field.isEmpty()&&!value.isEmpty(),!yearFrom.isEmpty()||!yearTo.isEmpty(),!dateFrom.isEmpty()||!dateTo.isEmpty(),!currency.isEmpty()||!priceFrom.isEmpty()||!priceTo.isEmpty(),!ALL.equals(photo),!ALL.equals(reading)})if(b)n++;return n;}
    JSONObject toJson()throws JSONException{
        return new JSONObject().put("categories",new JSONArray(categories)).put("states",new JSONArray(states)).put("author",author).put("tag",tag).put("location",location).put("genre",genre).put("field",field).put("value",value).put("yearFrom",yearFrom).put("yearTo",yearTo).put("dateFrom",dateFrom).put("dateTo",dateTo).put("priceFrom",priceFrom).put("priceTo",priceTo).put("currency",currency).put("photo",photo).put("reading",reading);
    }
    static CatalogFilter fromJson(JSONObject j)throws Exception{
        CatalogFilter f=new CatalogFilter();JSONArray c=j.optJSONArray("categories"),s=j.optJSONArray("states");for(int i=0;c!=null&&i<c.length();i++)f.categories.add(c.getString(i));for(int i=0;s!=null&&i<s.length();i++)f.states.add(s.getString(i));
        f.author=j.optString("author");f.tag=j.optString("tag");f.location=j.optString("location");f.genre=j.optString("genre");f.field=j.optString("field");f.value=j.optString("value");f.yearFrom=j.optString("yearFrom");f.yearTo=j.optString("yearTo");f.dateFrom=j.optString("dateFrom");f.dateTo=j.optString("dateTo");f.priceFrom=j.optString("priceFrom");f.priceTo=j.optString("priceTo");f.currency=j.optString("currency");f.photo=j.optString("photo",ALL);f.reading=j.optString("reading",ALL);f.validate();return f;
    }
}
