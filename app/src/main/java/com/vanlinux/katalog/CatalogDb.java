package com.vanlinux.katalog;

import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

final class CatalogDb extends SQLiteOpenHelper {
    CatalogDb(Context context){super(context,"katalog.db",null,1);}
    @Override public void onConfigure(SQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE categories (name TEXT PRIMARY KEY NOT NULL, fields TEXT NOT NULL)");
        db.execSQL("CREATE TABLE records (id TEXT PRIMARY KEY NOT NULL, category TEXT NOT NULL REFERENCES categories(name), fields TEXT NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE record_photos (record_id TEXT NOT NULL REFERENCES records(id) ON DELETE CASCADE, position INTEGER NOT NULL, photo_id TEXT NOT NULL, PRIMARY KEY(record_id, position))");
        db.execSQL("CREATE TABLE metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        db.execSQL("CREATE INDEX records_category ON records(category)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){throw new IllegalStateException("Migración SQLite no disponible");}
    static boolean initialized(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("SELECT value FROM metadata WHERE key='initialized'",null)){return c.moveToFirst();}
    }
    static void markInitialized(SQLiteDatabase db){
        ContentValues v=new ContentValues();v.put("key","initialized");v.put("value","1");db.insertOrThrow("metadata",null,v);
    }
    static String metadata(SQLiteDatabase db,String key){
        try(Cursor c=db.rawQuery("SELECT value FROM metadata WHERE key=?",new String[]{key})){return c.moveToFirst()?c.getString(0):null;}
    }
    static void putMetadata(SQLiteDatabase db,String key,String value){ContentValues v=new ContentValues();v.put("key",key);v.put("value",value);db.insertWithOnConflict("metadata",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
    static void putRules(SQLiteDatabase db, JSONObject rules){
        ContentValues v=new ContentValues();v.put("key","categoryRules");v.put("value",rules.toString());db.insertWithOnConflict("metadata",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    static void putCategory(SQLiteDatabase db,String name,JSONArray fields){
        ContentValues v=new ContentValues();v.put("name",name);v.put("fields",fields.toString());
        if(db.update("categories",v,"name=?",new String[]{name})==0)db.insertOrThrow("categories",null,v);
    }
    static void putRecord(SQLiteDatabase db,JSONObject item)throws JSONException{
        String id=item.getString("id");
        ContentValues v=new ContentValues();v.put("id",id);v.put("category",item.getString("category"));v.put("fields",item.getJSONObject("fields").toString());v.put("updated_at",item.optLong("updatedAt",System.currentTimeMillis()));
        if(db.update("records",v,"id=?",new String[]{id})==0)db.insertOrThrow("records",null,v);
        db.delete("record_photos","record_id=?",new String[]{id});
        JSONArray photos=item.getJSONArray("photos");
        for(int i=0;i<photos.length();i++){ContentValues p=new ContentValues();p.put("record_id",id);p.put("position",i);p.put("photo_id",photos.getString(i));db.insertOrThrow("record_photos",null,p);}
    }
    static JSONObject load(SQLiteDatabase db)throws JSONException{
        JSONObject cats=new JSONObject();JSONArray items=new JSONArray();Map<String,JSONObject> byId=new HashMap<>();
        try(Cursor c=db.rawQuery("SELECT name, fields FROM categories ORDER BY rowid",null)){while(c.moveToNext())cats.put(c.getString(0),new JSONArray(c.getString(1)));}
        try(Cursor c=db.rawQuery("SELECT id, category, fields, updated_at FROM records ORDER BY rowid",null)){
            while(c.moveToNext()){JSONObject o=new JSONObject().put("id",c.getString(0)).put("category",c.getString(1)).put("fields",new JSONObject(c.getString(2))).put("updatedAt",c.getLong(3)).put("photos",new JSONArray());items.put(o);byId.put(c.getString(0),o);}
        }
        try(Cursor c=db.rawQuery("SELECT record_id,photo_id FROM record_photos ORDER BY record_id,position",null)){while(c.moveToNext())byId.get(c.getString(0)).getJSONArray("photos").put(c.getString(1));}
        JSONObject out=new JSONObject().put("schema",1).put("categories",cats).put("items",items);try(Cursor c=db.rawQuery("SELECT value FROM metadata WHERE key='categoryRules'",null)){if(c.moveToFirst())out.put("categoryRules",new JSONObject(c.getString(0)));}String sync=metadata(db,"sync");if(sync!=null)out.put("sync",new JSONObject(sync));return out;
    }
}
