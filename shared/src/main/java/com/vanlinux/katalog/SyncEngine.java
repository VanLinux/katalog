package com.vanlinux.katalog;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Offline, per-UUID version vectors. Missing records are not deletions. No wall-clock ordering. */
public final class SyncEngine {
    public static final String KEY="sync";
    private static final long MAX_COUNTER=1_000_000_000_000L;
    public static JSONObject copy(JSONObject o)throws JSONException{return new JSONObject(o.toString());}
    static JSONObject entries(JSONObject data)throws JSONException{
        if(!data.has(KEY))return new JSONObject();
        JSONObject sync=data.getJSONObject(KEY);if(sync.optInt("version")!=1)throw new JSONException("Versión de sincronización no compatible");return sync.getJSONObject("entries");
    }
    static Map<String,JSONObject> records(JSONObject data)throws JSONException{
        if(data.optInt("schema")!=1)throw new JSONException("Esquema incompatible");
        JSONObject categories=data.getJSONObject("categories");Iterator<String> ck=categories.keys();while(ck.hasNext()){String k=ck.next();if(k.trim().isEmpty())throw new JSONException("Categoría vacía");JSONArray a=categories.getJSONArray(k);for(int i=0;i<a.length();i++)if(!(a.get(i) instanceof String))throw new JSONException("Campo de categoría inválido");}
        Map<String,JSONObject> map=new LinkedHashMap<>();JSONArray items=data.getJSONArray("items");
        for(int i=0;i<items.length();i++){
            JSONObject o=items.getJSONObject(i),fields=o.getJSONObject("fields");String id=o.getString("id");
            if(id.isEmpty()||id.length()>256||map.put(id,o)!=null||!categories.has(o.optString("category"))||fields.optString("Título").trim().isEmpty())throw new JSONException("Ficha inválida o duplicada");
            Iterator<String> keys=fields.keys();while(keys.hasNext())if(!(fields.get(keys.next()) instanceof String))throw new JSONException("Valor de campo inválido");
            JSONArray photos=o.getJSONArray("photos");if(photos.length()>12)throw new JSONException("Más de 12 fotos");for(int j=0;j<photos.length();j++)if(!validHash(photos.getString(j)))throw new JSONException("Referencia de fotografía inválida");
        }return map;
    }
    static boolean validHash(String s){return s!=null&&s.matches("[a-f0-9]{64}");}
    static String sha(byte[] bytes)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    private static String hex(byte[] bytes){StringBuilder b=new StringBuilder();for(byte value:bytes)b.append(String.format(Locale.ROOT,"%02x",value&255));return b.toString();}
    private static void piece(MessageDigest d,String value){byte[] a=value.getBytes(StandardCharsets.UTF_8);int n=a.length;d.update(new byte[]{(byte)(n>>>24),(byte)(n>>>16),(byte)(n>>>8),(byte)n});d.update(a);}
    static String hash(JSONObject record)throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");piece(d,"katalog-record-1");piece(d,record.getString("category"));
        JSONObject fields=record.getJSONObject("fields");TreeSet<String> keys=new TreeSet<>();fields.keys().forEachRemaining(keys::add);piece(d,String.valueOf(keys.size()));for(String k:keys){piece(d,k);piece(d,fields.getString(k));}
        JSONArray photos=record.getJSONArray("photos");piece(d,String.valueOf(photos.length()));for(int i=0;i<photos.length();i++)piece(d,photos.getString(i));return hex(d.digest());
    }
    private static Map<String,Long> clock(JSONObject entry)throws JSONException{
        Map<String,Long> out=new TreeMap<>();if(entry==null)return out;JSONObject c=entry.getJSONObject("clock");Iterator<String> k=c.keys();while(k.hasNext()){String id=k.next();Object val=c.get(id);long n=c.getLong(id);if(!id.matches("[a-zA-Z0-9-]{1,80}")||!(val instanceof Number)||((Number)val).doubleValue()!=n||n<1||n>MAX_COUNTER||out.size()>=128)throw new JSONException("Reloj de sincronización inválido");out.put(id,n);}return out;
    }
    private static JSONObject version(Map<String,Long> c,JSONObject item)throws Exception{
        if(c.size()>128)throw new IOException("Demasiados dispositivos en una ficha");JSONObject clock=new JSONObject();for(Map.Entry<String,Long> e:c.entrySet())clock.put(e.getKey(),e.getValue());return new JSONObject().put("clock",clock).put("deleted",item==null).put("hash",item==null?"":hash(item));
    }
    private static void bump(Map<String,Long> c,String device)throws IOException{long n=c.getOrDefault(device,0L);if(n>=MAX_COUNTER)throw new IOException("Contador de sincronización agotado");c.put(device,n+1);}
    private static Map<String,Long> join(Map<String,Long> a,Map<String,Long> b){Map<String,Long> r=new TreeMap<>(a);for(Map.Entry<String,Long> e:b.entrySet())r.merge(e.getKey(),e.getValue(),Math::max);return r;}
    /** 1 local dominates, -1 other dominates, 0 equal/concurrent. */
    private static int order(Map<String,Long> a,Map<String,Long> b){boolean greater=false,less=false;Set<String> keys=new HashSet<>(a.keySet());keys.addAll(b.keySet());for(String k:keys){int n=Long.compare(a.getOrDefault(k,0L),b.getOrDefault(k,0L));greater|=n>0;less|=n<0;}return greater&&!less?1:less&&!greater?-1:0;}
    private static void validateEntries(JSONObject data,Map<String,JSONObject> records)throws Exception{
        JSONObject e=entries(data);Iterator<String> keys=e.keys();while(keys.hasNext()){String id=keys.next();JSONObject v=e.getJSONObject(id);if(id.isEmpty()||id.length()>256||clock(v).isEmpty()||!(v.get("deleted") instanceof Boolean))throw new JSONException("Revisión inválida");JSONObject item=records.get(id);if(v.getBoolean("deleted")!=(item==null)||!v.optString("hash").equals(item==null?"":hash(item)))throw new JSONException("Revisión no coincide con la ficha: "+id);}
        if(data.has(KEY))for(String id:records.keySet())if(!e.has(id))throw new JSONException("Falta revisión de ficha");
    }
    public static void validate(JSONObject data)throws Exception{validateEntries(data,records(data));}
    /** Local changes, including explicit physical deletes, become causally versioned. */
    public static JSONObject reconcile(JSONObject data,String device)throws Exception{
        Map<String,JSONObject> items=records(data);JSONObject old=entries(data),out=new JSONObject();Set<String> ids=new LinkedHashSet<>(items.keySet());old.keys().forEachRemaining(ids::add);
        for(String id:ids){JSONObject item=items.get(id),before=old.optJSONObject(id);Map<String,Long> c=clock(before);
            if(before==null||before.optBoolean("deleted")!=(item==null)||!before.optString("hash").equals(item==null?"":hash(item))||c.isEmpty())bump(c,device);
            out.put(id,version(c,item));
        }return data.put(KEY,new JSONObject().put("version",1).put("entries",out));
    }
    public enum Choice{LOCAL,REMOTE,BOTH}
    public static final class Conflict{
        public final String id;public final JSONObject local,remote;
        Conflict(String id,JSONObject l,JSONObject r){this.id=id;local=l;remote=r;}
        public String title(){return (local!=null?local:remote).optJSONObject("fields").optString("Título");}
        public boolean canBoth(){return local!=null&&remote!=null;}
    }
    private static final class Row{
        String id;JSONObject local,remote,selected;JSONObject lv,rv;boolean conflict,hasSelection;
        Row(String id,JSONObject l,JSONObject r,JSONObject lv,JSONObject rv){this.id=id;local=l;remote=r;this.lv=lv;this.rv=rv;}
    }
    public static final class Plan{
        final JSONObject local,remote;final List<Row> rows=new ArrayList<>();public final List<Conflict> conflicts=new ArrayList<>();
        public int additions,updates,deletions,unchanged;public final String base;
        Plan(JSONObject l,JSONObject r)throws Exception{base=l.toString();local=copy(l);remote=copy(r);}
        public JSONObject resolve(Map<String,Choice> choices,String device)throws Exception{
            JSONObject result=copy(local),cats=result.getJSONObject("categories"),other=remote.getJSONObject("categories");
            Iterator<String> keys=other.keys();while(keys.hasNext()){String k=keys.next();LinkedHashSet<String> all=new LinkedHashSet<>();JSONArray a=cats.optJSONArray(k),b=other.getJSONArray(k);for(int i=0;a!=null&&i<a.length();i++)all.add(a.getString(i));for(int i=0;i<b.length();i++)all.add(b.getString(i));cats.put(k,new JSONArray(all));}
            JSONObject rules=result.optJSONObject("categoryRules"),incoming=remote.optJSONObject("categoryRules");if(rules==null)rules=new JSONObject();if(incoming!=null){Iterator<String> rc=incoming.keys();while(rc.hasNext()){String cat=rc.next();JSONObject own=rules.optJSONObject(cat),otherRules=incoming.getJSONObject(cat);if(own==null){own=new JSONObject();rules.put(cat,own);}Iterator<String> k=otherRules.keys();while(k.hasNext()){String f=k.next();if(!own.has(f))own.put(f,otherRules.getJSONObject(f));}}}result.put("categoryRules",rules);
            JSONArray items=new JSONArray();JSONObject revisions=new JSONObject();
            for(Row row:rows){Map<String,Long> c=join(clock(row.lv),clock(row.rv));JSONObject selected=row.selected;
                if(row.conflict){Choice choice=choices.get(row.id);if(choice==null)throw new IOException("Resuelve todos los conflictos antes de continuar");if(choice==Choice.BOTH&&! (row.local!=null&&row.remote!=null))throw new IOException("No se puede duplicar una ficha eliminada");
                    selected=choice==Choice.REMOTE?row.remote:row.local;bump(c,device);
                    if(choice==Choice.BOTH){JSONObject clone=copy(row.remote);String id=UUID.randomUUID().toString();clone.put("id",id);items.put(clone);Map<String,Long> newClock=new TreeMap<>();bump(newClock,device);revisions.put(id,version(newClock,clone));}
                }
                if(c.isEmpty())bump(c,device);
                if(selected!=null)items.put(copy(selected));revisions.put(row.id,version(c,selected));
            }
            result.put("items",items).put(KEY,new JSONObject().put("version",1).put("entries",revisions));validate(result);return result;
        }
    }
    public static Plan plan(JSONObject local,JSONObject remote)throws Exception{
        validate(local);validate(remote);Map<String,JSONObject> l=records(local),r=records(remote);JSONObject le=entries(local),re=entries(remote);
        Set<String> ids=new LinkedHashSet<>(l.keySet());ids.addAll(r.keySet());le.keys().forEachRemaining(ids::add);re.keys().forEachRemaining(ids::add);
        Plan p=new Plan(local,remote);
        for(String id:ids){JSONObject a=l.get(id),b=r.get(id),lv=le.optJSONObject(id),rv=re.optJSONObject(id);boolean hasLocal=a!=null||lv!=null,hasRemote=b!=null||rv!=null;
            Row row=new Row(id,a,b,lv,rv);p.rows.add(row);
            if(!hasRemote)row.selected=a;
            else if(!hasLocal)row.selected=b;
            else if(a==null&&b==null||a!=null&&b!=null&&hash(a).equals(hash(b)))row.selected=a;
            else{
                int relation=lv==null||rv==null?0:order(clock(lv),clock(rv));
                if(relation>0)row.selected=a;else if(relation<0)row.selected=b;else{row.conflict=true;p.conflicts.add(new Conflict(id,a,b));continue;}
            }
            if(a==null&&row.selected!=null)p.additions++;else if(a!=null&&row.selected==null)p.deletions++;else if(a!=null&&row.selected!=null&&!hash(a).equals(hash(row.selected)))p.updates++;else p.unchanged++;
        }return p;
    }
}
