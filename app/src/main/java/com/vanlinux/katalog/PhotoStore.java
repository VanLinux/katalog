package com.vanlinux.katalog;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.util.Base64;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** Content-addressed image files, separate from SQLite metadata. */
final class PhotoStore {
    static final int MAX_SIDE = 3200, MAX_IMAGE = 8 * 1024 * 1024;
    private final File directory;
    private final Context context;

    PhotoStore(Context context) throws IOException {
        this.context=context;
        directory=new File(context.getFilesDir(),"photos");
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("No se pudo crear el almacén de fotos");
    }
    static boolean validId(String id){return id!=null&&id.matches("[a-f0-9]{64}");}
    private File original(String id){if(!validId(id))throw new IllegalArgumentException("Referencia de imagen inválida");return new File(directory,id+".img");}
    private File thumbnail(String id){if(!validId(id))throw new IllegalArgumentException("Referencia de imagen inválida");return new File(directory,id+".thumb.jpg");}
    boolean exists(String id){return validId(id)&&original(id).isFile();}
    String importBase64(String encoded)throws Exception{return importBase64(encoded,null);}
    String importBase64(String encoded,Set<String> created)throws Exception{
        if(encoded.length()>(MAX_IMAGE*4L/3+32))throw new IOException("Fotografía de respaldo demasiado grande");
        byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);
        return store(bytes,created);
    }
    String base64(String id)throws IOException{
        File file=original(id);if(!file.isFile())throw new IOException("Falta una fotografía del catálogo");
        try(InputStream in=new FileInputStream(file)){return Base64.encodeToString(bytes(in,MAX_IMAGE),Base64.NO_WRAP);}
    }
    String fromUri(Uri uri)throws Exception{
        Bitmap b;
        if(Build.VERSION.SDK_INT>=28){
            b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(),uri),(decoder,info,source)->{
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                float ratio=Math.min(1f,MAX_SIDE/(float)Math.max(w,h));
                decoder.setTargetSize(Math.max(1,(int)(w*ratio)),Math.max(1,(int)(h*ratio)));
            });
        }else{
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
            try(InputStream in=context.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
            if(o.outWidth<1||o.outHeight<1)throw new IOException("Formato de imagen inválido");
            o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>MAX_SIDE*1.5)o.inSampleSize*=2;
            o.inJustDecodeBounds=false;try(InputStream in=context.getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}
            if(b==null)throw new IOException("No se pudo leer la imagen");
            try(InputStream in=context.getContentResolver().openInputStream(uri)){
                int orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
                Matrix m=new Matrix();
                switch(orientation){
                    case ExifInterface.ORIENTATION_ROTATE_90:m.postRotate(90);break;
                    case ExifInterface.ORIENTATION_ROTATE_180:m.postRotate(180);break;
                    case ExifInterface.ORIENTATION_ROTATE_270:m.postRotate(270);break;
                    case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.postScale(-1,1);break;
                    case ExifInterface.ORIENTATION_FLIP_VERTICAL:m.postScale(1,-1);break;
                    case ExifInterface.ORIENTATION_TRANSPOSE:m.postRotate(90);m.postScale(-1,1);break;
                    case ExifInterface.ORIENTATION_TRANSVERSE:m.postRotate(270);m.postScale(-1,1);break;
                }
                if(!m.isIdentity()){Bitmap rotated=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(rotated!=b)b.recycle();b=rotated;}
            }catch(IOException ignored){}
        }
        try {
            float ratio=Math.min(1f,MAX_SIDE/(float)Math.max(b.getWidth(),b.getHeight()));
            if(ratio<1){Bitmap scaled=Bitmap.createScaledBitmap(b,Math.max(1,(int)(b.getWidth()*ratio)),Math.max(1,(int)(b.getHeight()*ratio)),true);if(scaled!=b)b.recycle();b=scaled;}
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            if(!b.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("No se pudo comprimir la fotografía");
            if(out.size()>MAX_IMAGE){out.reset();b.compress(Bitmap.CompressFormat.JPEG,78,out);}
            return store(out.toByteArray());
        }finally{b.recycle();}
    }
    String store(byte[] bytes)throws Exception{return store(bytes,null);}
    String store(byte[] bytes,Set<String> created)throws Exception{
        if(bytes.length==0||bytes.length>MAX_IMAGE)throw new IOException("Fotografía demasiado grande (máximo 8 MiB)");
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<1||bounds.outHeight<1||(long)bounds.outWidth*bounds.outHeight>100_000_000L)throw new IOException("Fotografía inválida");
        String id=sha256(bytes);
        File dst=original(id);
        if(!dst.exists()){
            File tmp=File.createTempFile("photo-",".tmp",directory);
            try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
                if(!tmp.renameTo(dst)&&!dst.isFile())throw new IOException("No se pudo almacenar la foto");
                if(created!=null)created.add(id);
            }finally{tmp.delete();}
        }
        return id;
    }
    static String sha256(byte[] bytes)throws Exception{
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder id=new StringBuilder(64);for(byte b:hash)id.append(String.format(Locale.ROOT,"%02x",b&255));return id.toString();
    }
    byte[] raw(String id)throws IOException{
        try(InputStream in=new FileInputStream(original(id))){return bytes(in,MAX_IMAGE);}
    }
    void discard(String id){if(validId(id)){original(id).delete();thumbnail(id).delete();}}
    Bitmap preview(String id,boolean small){
        try{
            if(small){
                File thumb=thumbnail(id);
                if(thumb.isFile()){Bitmap cached=BitmapFactory.decodeFile(thumb.getPath());if(cached!=null)return cached;}
                Bitmap b=sample(original(id),480);
                if(b!=null){try(FileOutputStream out=new FileOutputStream(thumb)){b.compress(Bitmap.CompressFormat.JPEG,83,out);}catch(IOException ignored){}}
                return b;
            }
            return sample(original(id),1600);
        }catch(Exception e){return null;}
    }
    private static Bitmap sample(File f,int max){
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);
        if(o.outWidth<1||o.outHeight<1)return null;
        o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>max*2)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);
        if(b==null)return null;float ratio=Math.min(1f,max/(float)Math.max(b.getWidth(),b.getHeight()));
        if(ratio==1f)return b;Bitmap scaled=Bitmap.createScaledBitmap(b,Math.max(1,(int)(b.getWidth()*ratio)),Math.max(1,(int)(b.getHeight()*ratio)),true);if(scaled!=b)b.recycle();return scaled;
    }
    long size(){long n=0;File[] files=directory.listFiles();if(files!=null)for(File f:files)n+=f.length();return n;}
    int clean(Set<String> used){
        int n=0;File[] files=directory.listFiles();if(files!=null)for(File f:files){
            String name=f.getName();String id=name.endsWith(".img")?name.substring(0,name.length()-4):name.endsWith(".thumb.jpg")?name.substring(0,name.length()-10):"";
            if(validId(id)&&!used.contains(id)&&f.delete())n++;
        }return n;
    }
    static byte[] bytes(InputStream in,int limit)throws IOException{
        if(in==null)throw new IOException("No se pudo abrir el archivo");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[16384];int n;
        while((n=in.read(buf))!=-1){if((long)out.size()+n>limit)throw new IOException("Archivo demasiado grande");out.write(buf,0,n);}
        return out.toByteArray();
    }
}
