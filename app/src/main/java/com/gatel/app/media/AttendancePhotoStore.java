package com.gatel.app.media;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import androidx.exifinterface.media.ExifInterface;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AttendancePhotoStore {
    public static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final File staging;
    private final File committed;

    public AttendancePhotoStore(Context context) {
        File root=new File(context.getApplicationContext().getFilesDir(),"attendance_evidence");
        staging=new File(root,"staging");
        committed=new File(root,"committed");
    }

    public static boolean safeId(String id) {
        return id!=null && id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    public static String id() { return UUID.randomUUID().toString(); }

    private static File child(File parent,String id,String suffix) throws IOException {
        if (!safeId(id)) throw new IOException("Referensi foto tidak valid");
        File file=new File(parent,id+suffix).getCanonicalFile();
        if (!parent.getCanonicalFile().equals(file.getParentFile())) throw new IOException("Referensi foto tidak valid");
        return file;
    }

    public File raw(String id) throws IOException {
        if (!staging.isDirectory() && !staging.mkdirs()) throw new IOException("Penyimpanan foto tidak tersedia");
        File file=child(staging,id,".raw.jpg");
        if (!file.createNewFile()) throw new IOException("Foto sudah ada");
        return file;
    }

    public File normalize(String id,File raw) throws IOException {
        Bitmap original=decode(raw,1280);
        if (original==null) throw new IOException("Foto tidak dapat dibaca");
        Bitmap rotated=original;
        try {
            int orientation=new ExifInterface(raw.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            Matrix matrix=new Matrix();
            switch (orientation) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.setScale(-1,1); break;
                case ExifInterface.ORIENTATION_ROTATE_180: matrix.setRotate(180); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.setScale(1,-1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE: matrix.setRotate(90); matrix.postScale(-1,1); break;
                case ExifInterface.ORIENTATION_ROTATE_90: matrix.setRotate(90); break;
                case ExifInterface.ORIENTATION_TRANSVERSE: matrix.setRotate(-90); matrix.postScale(-1,1); break;
                case ExifInterface.ORIENTATION_ROTATE_270: matrix.setRotate(-90); break;
                default: break;
            }
            if (!matrix.isIdentity()) rotated=Bitmap.createBitmap(original,0,0,original.getWidth(),original.getHeight(),matrix,true);
            File image=staged(id);
            if (!image.createNewFile()) throw new IOException("Foto sudah ada");
            try (FileOutputStream stream=new FileOutputStream(image)) {
                if (!rotated.compress(Bitmap.CompressFormat.JPEG,90,stream)) throw new IOException("Foto tidak dapat disimpan");
                stream.getFD().sync();
            } catch (IOException failure) { image.delete(); throw failure; }
            return image;
        } finally {
            if (rotated!=original) rotated.recycle();
            original.recycle();
            raw.delete();
        }
    }

    public File staged(String id) throws IOException { return child(staging,id,".jpg"); }

    public File publish(String id,String expectedDigest) throws IOException {
        File source=staged(id);
        if (!source.isFile() || !digest(source).equals(expectedDigest)) throw new IOException("Bukti foto berubah atau hilang");
        if (!committed.isDirectory() && !committed.mkdirs()) throw new IOException("Penyimpanan bukti tidak tersedia");
        File target=child(committed,id,".jpg");
        if (target.exists() || !source.renameTo(target)) throw new IOException("Bukti foto tidak dapat disiapkan");
        return target;
    }

    public static String digest(File image) throws IOException {
        try (FileInputStream in=new FileInputStream(image)) {
            MessageDigest algorithm=MessageDigest.getInstance("SHA-256");
            byte[] bytes=new byte[8192];
            int read;
            while ((read=in.read(bytes))!=-1) algorithm.update(bytes,0,read);
            StringBuilder hex=new StringBuilder(64);
            for (byte value:algorithm.digest()) hex.append(String.format(java.util.Locale.ROOT,"%02x",value&255));
            return hex.toString();
        } catch (NoSuchAlgorithmException failure) { throw new IllegalStateException(failure); }
    }

    public static Bitmap decode(File file,int limit) {
        if (!file.isFile()) return null;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getPath(),options);
        if (options.outWidth<=0 || options.outHeight<=0) return null;
        int world=Math.max(options.outWidth,options.outHeight);
        options.inSampleSize=1;
        while (world/options.inSampleSize>limit) options.inSampleSize*=2;
        options.inJustDecodeBounds=false;
        return BitmapFactory.decodeFile(file.getPath(),options);
    }

    public Bitmap thumbnail(String id) throws IOException { return decode(child(committed,id,".jpg"),480); }

    public boolean deleteCommitted(String id) throws IOException {
        File image=child(committed,id,".jpg");
        return !image.exists() || image.delete();
    }

    public void abandon(String id) {
        try { staged(id).delete(); child(staging,id,".raw.jpg").delete(); }
        catch (IOException ignored) { }
    }

    public void sweep(Set<String> referenced,long now) {
        sweepStaging(now);
        sweep(committed,referenced,now);
    }

    public void sweepStaging(long now) {sweep(staging,java.util.Collections.emptySet(),now);}

    private static void sweep(File directory,Set<String> keep,long now) {
        File[] files=directory.listFiles();
        if (files==null) return;
        for (File file:files) {
            String id=file.getName().replaceFirst("(?:\\.raw)?\\.jpg$","");
            if (safeId(id) && !keep.contains(id) && now-file.lastModified()>86_400_000L) file.delete();
        }
    }
}
