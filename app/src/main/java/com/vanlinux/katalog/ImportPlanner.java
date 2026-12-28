package com.vanlinux.katalog;

import org.json.*;
import java.text.Normalizer;
import java.util.*;

/** Plans imports without modifying SQLite. Exact UUIDs and possible bibliographic
 * matches are treated separately so legitimate copies can be preserved. */
final class ImportPlanner {
    enum Mode {
        SKIP_POSSIBLE("Omitir coincidencias"), PRESERVE_COPIES("Conservar ejemplares distintos"), UPDATE_UUID("Actualizar UUID existentes");
        final String label; Mode(String label){this.label=label;}
    }
    enum Action {ADD, UPDATE, SKIP}
    static final class Entry {
        final JSONObject item;
        final Action action;
        final String reason;
        Entry(JSONObject item,Action action,String reason){this.item=item;this.action=action;this.reason=reason;}
    }
    static final class Plan {
        final JSONObject incoming;
        final Mode mode;
        final List<Entry> entries=new ArrayList<>();
        int added,updated,skipped,possible;
        Plan(JSONObject incoming,Mode mode){this.incoming=incoming;this.mode=mode;}
    }
    static Plan build(JSONObject incoming,List<JSONObject> current,Mode mode)throws JSONException {
        Catalog.checked(incoming);
        Plan p=new Plan(incoming,mode);
        Set<String> ids=new HashSet<>();
        Map<String,String> codes=new HashMap<>();
        Map<String,List<JSONObject>> signatures=new HashMap<>();
        for(JSONObject o:current)index(o,ids,codes,signatures);
        JSONArray records=incoming.getJSONArray("items");
        for(int i=0;i<records.length();i++){
            JSONObject item=records.getJSONObject(i);String id=item.getString("id");
            boolean duplicateId=ids.contains(id);
            String reason=duplicateId?"UUID existente":match(item,codes,signatures);
            boolean possible=!duplicateId&&reason!=null;
            if(possible)p.possible++;
            Action action;
            if(duplicateId)action=mode==Mode.UPDATE_UUID?Action.UPDATE:Action.SKIP;
            else if(possible&&mode==Mode.SKIP_POSSIBLE)action=Action.SKIP;
            else action=Action.ADD;
            p.entries.add(new Entry(item,action,reason==null?"Sin coincidencia":reason));
            if(action==Action.ADD){p.added++;index(item,ids,codes,signatures);}
            else if(action==Action.UPDATE){p.updated++;index(item,ids,codes,signatures);}
            else p.skipped++;
        }
        return p;
    }
    private static void index(JSONObject item,Set<String> ids,Map<String,String> codes,Map<String,List<JSONObject>> signatures){
        ids.add(item.optString("id"));for(String code:Catalog.codes(item))codes.putIfAbsent(code,Catalog.title(item));
        String sig=signature(item);if(sig!=null)signatures.computeIfAbsent(sig,k->new ArrayList<>()).add(item);
    }
    private static String match(JSONObject item,Map<String,String> codes,Map<String,List<JSONObject>> signatures){
        Set<String> own=Catalog.codes(item);
        for(String code:own)if(codes.containsKey(code))return "Código coincide con «"+codes.get(code)+"»";
        String sig=signature(item);List<JSONObject> similar=sig==null?null:signatures.get(sig);
        if(similar!=null)for(JSONObject other:similar){
            // Different nonempty identifiers are evidence of a different edition.
            if(own.isEmpty()||Catalog.codes(other).isEmpty())return "Título, autor y edición similares";
        }
        return null;
    }
    private static String normalize(String v){
        return Normalizer.normalize(v.trim().toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replaceAll("\\s+"," ");
    }
    private static String signature(JSONObject item){
        String title=normalize(Catalog.title(item)),author=normalize(Catalog.field(item,"Autor / artista"));
        if(title.isEmpty()||author.isEmpty())return null;
        return String.join("\u001f",normalize(item.optString("category")),title,author,normalize(Catalog.field(item,"Edición")),normalize(Catalog.field(item,"Número / tomo")),normalize(Catalog.field(item,"Año")));
    }
}
