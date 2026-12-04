package com.gatel.app.services;

import com.gatel.app.models.Attendance;
import com.gatel.app.models.AttendanceEvidence;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public final class ReportCsv {
    private ReportCsv() { }

    public static String field(String value) {
        int start = 0;
        while (start < value.length() && (Character.isWhitespace(value.charAt(start))
                || Character.isSpaceChar(value.charAt(start)) || Character.isISOControl(value.charAt(start))
                || Character.getType(value.charAt(start)) == Character.FORMAT)) start++;
        if (start < value.length() && "=+-@".indexOf(value.charAt(start)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public static String export(List<Attendance> rows) {
        return export(rows,java.util.Collections.emptyMap(),java.util.Collections.emptyMap());
    }

    public static String export(List<Attendance> rows,java.util.Map<Long,String> sensorSources,
                                java.util.Map<Long,List<AttendanceEvidence>> evidence) {
        StringBuilder csv = new StringBuilder("ID,ID Pengguna,Nama,Lokasi,Tanggal,Check-in,Check-out,Status,Ketepatan,Durasi (detik),Pelacakan (detik),Jarak pelacakan (m),Jumlah titik,Sumber GPS masuk,Sumber GPS keluar,Kamera masuk,Kamera keluar,Deteksi wajah masuk,Deteksi wajah keluar,Sumber pelacakan,Ringkasan sensor\n");
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        formatter.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
        for (Attendance item : rows) {
            String start = formatter.format(new Date(item.start()));
            AttendanceEvidence in=null,out=null;
            for (AttendanceEvidence row:evidence.getOrDefault(item.id(),java.util.Collections.emptyList())) {
                if ("CHECK_IN".equals(row.type())) in=row; else if ("CHECK_OUT".equals(row.type())) out=row;
            }
            csv.append(item.id()).append(',').append(field(item.identifier())).append(',').append(field(item.worker()))
                    .append(',').append(field(item.location())).append(',').append(start,0,10).append(',').append(start)
                    .append(',').append(item.end() == 0 ? "" : formatter.format(new Date(item.end())))
                    .append(',').append(item.status()).append(',').append(item.punctuality()).append(',')
                    .append(item.duration()).append(',').append(item.tracked()).append(',').append(item.distance())
                    .append(',').append(item.points()).append(',').append(in==null?"":in.gpsSource())
                    .append(',').append(out==null?"":out.gpsSource())
                    .append(',').append(in==null?"":in.cameraSource()).append(',').append(out==null?"":out.cameraSource())
                    .append(',').append(in==null?"":in.faceSource()).append(',').append(out==null?"":out.faceSource())
                    .append(',').append(item.trackingSource()).append(',')
                    .append(field(sensorSources.getOrDefault(item.id(),""))).append('\n');
        }
        return csv.toString();
    }
}